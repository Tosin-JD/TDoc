package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId

data class DocumentSelectionState(
    val range: DocumentRange?,
    val revision: DocumentRevision? = null
)

class RichDocumentTransactionHistory(
    private val maxSteps: Int = 100,
    private val coalesceWindowMs: Long = 700L,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    data class Entry(
        val before: ParsedDocument,
        var after: ParsedDocument,
        var transaction: DocumentTransaction
    )

    private val undo = ArrayDeque<Entry>()
    private val redo = ArrayDeque<Entry>()
    private var lastCoalesceKey: String? = null
    private var lastRecordedAt: Long = 0L

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun record(before: ParsedDocument, after: ParsedDocument, transaction: DocumentTransaction) {
        redo.clear()
        val timestamp = now()
        if (transaction.coalesceKey != null &&
            transaction.coalesceKey == lastCoalesceKey &&
            timestamp - lastRecordedAt in 0L..coalesceWindowMs &&
            undo.isNotEmpty()
        ) {
            undo.last().after = after
            undo.last().transaction = undo.last().transaction.copy(
                selectionAfter = transaction.selectionAfter
            )
            lastRecordedAt = timestamp
            return
        }
        undo.addLast(Entry(before, after, transaction))
        while (undo.size > maxSteps) undo.removeFirst()
        lastCoalesceKey = transaction.coalesceKey
        lastRecordedAt = timestamp
    }

    fun undo(): Entry? = undo.removeLastOrNull()?.also {
        redo.addLast(it)
        lastCoalesceKey = null
        lastRecordedAt = 0L
    }

    fun redo(): Entry? = redo.removeLastOrNull()?.also {
        undo.addLast(it)
        lastCoalesceKey = null
        lastRecordedAt = 0L
    }

    fun clear() {
        undo.clear()
        redo.clear()
        lastCoalesceKey = null
        lastRecordedAt = 0L
    }
}

class RichDocumentStore(
    initialDocument: ParsedDocument = ParsedDocument()
) {
    private val engine = RichDocumentEditingEngine()
    val history = RichDocumentTransactionHistory()
    var document: ParsedDocument = initialDocument
        private set
    var revision: DocumentRevision = DocumentRevision(0)
        private set
    var selectionState: DocumentSelectionState = DocumentSelectionState(null, revision)
        private set

    fun traverseBlocks(includeStories: Boolean = true): List<RichBlockLocation> =
        RichDocumentTraversal.allBlocks(document, includeStories)

    fun position(
        blockId: StableNodeId,
        utf16Offset: Int
    ): com.tosin.docprocessor.domain.document.model.DocumentPosition? {
        val location = RichDocumentTraversal.find(document, blockId) ?: return null
        if (utf16Offset !in 0..RichDocumentTraversal.textLength(location.block)) return null
        return com.tosin.docprocessor.domain.document.model.DocumentPosition(blockId, utf16Offset = utf16Offset)
    }

    fun setSelection(range: DocumentRange?): Boolean {
        if (range != null) {
            val anchor = RichDocumentTraversal.find(document, range.anchor.blockId) ?: return false
            val focus = RichDocumentTraversal.find(document, range.focus.blockId) ?: return false
            if (range.anchor.utf16Offset !in 0..RichDocumentTraversal.textLength(anchor.block) ||
                range.focus.utf16Offset !in 0..RichDocumentTraversal.textLength(focus.block)
            ) return false
        }
        selectionState = DocumentSelectionState(range, revision)
        return true
    }

    fun replace(document: ParsedDocument) {
        this.document = document
        revision = DocumentRevision(revision.value + 1)
        history.clear()
        selectionState = DocumentSelectionState(null, revision)
    }

    fun replaceWithHistory(
        document: ParsedDocument,
        label: String,
        coalesceKey: String? = null
    ): DocumentEditResult {
        val before = this.document
        if (before == document) {
            return DocumentEditResult.Failure("Rich document did not change")
        }
        val transaction = DocumentTransaction(
            id = TransactionId("replace:${revision.value + 1}"),
            revisionBefore = revision,
            operations = emptyList(),
            coalesceKey = coalesceKey,
            label = label
        )
        val success = DocumentEditResult.Success(
            document = document,
            revision = DocumentRevision(revision.value + 1),
            transaction = transaction,
            caret = null
        )
        this.document = document
        revision = success.revision
        history.record(before, document, transaction)
        selectionState = DocumentSelectionState(null, revision)
        return success
    }

    fun synchronize(document: ParsedDocument) {
        this.document = document
        revision = DocumentRevision(revision.value + 1)
        val current = selectionState.range
        val anchor = current?.let { RichDocumentTraversal.find(document, it.anchor.blockId) }
        val focus = current?.let { RichDocumentTraversal.find(document, it.focus.blockId) }
        val retained = current?.takeIf {
            anchor != null && focus != null &&
                    it.anchor.utf16Offset in 0..RichDocumentTraversal.textLength(anchor.block) &&
                    it.focus.utf16Offset in 0..RichDocumentTraversal.textLength(focus.block)
        }
        selectionState = DocumentSelectionState(retained, revision)
    }

    fun commit(transaction: DocumentTransaction): DocumentEditResult {
        val result = engine.apply(document, revision, transaction)
        if (result is DocumentEditResult.Success) {
            val before = document
            document = result.document
            revision = result.revision
            val beforeSelection = transaction.selectionBefore ?: selectionState.range
            val afterSelection = transaction.selectionAfter ?: result.caret?.let {
                DocumentRange(it, it)
            }
            val recorded = result.transaction.copy(
                selectionBefore = beforeSelection,
                selectionAfter = afterSelection
            )
            history.record(before, result.document, recorded)
            selectionState = DocumentSelectionState(afterSelection, revision)
            return result.copy(transaction = recorded)
        }
        return result
    }

    fun undo(): DocumentEditResult? {
        val entry = history.undo() ?: return null
        document = entry.before
        revision = DocumentRevision(revision.value + 1)
        selectionState = DocumentSelectionState(entry.transaction.selectionBefore, revision)
        return DocumentEditResult.Success(
            document = entry.before,
            revision = revision,
            transaction = entry.transaction,
            caret = entry.transaction.selectionBefore?.anchor
        )
    }

    fun redo(): DocumentEditResult? {
        val entry = history.redo() ?: return null
        document = entry.after
        revision = DocumentRevision(revision.value + 1)
        selectionState = DocumentSelectionState(entry.transaction.selectionAfter, revision)
        return DocumentEditResult.Success(
            document = entry.after,
            revision = revision,
            transaction = entry.transaction,
            caret = entry.transaction.selectionAfter?.anchor
        )
    }
}
