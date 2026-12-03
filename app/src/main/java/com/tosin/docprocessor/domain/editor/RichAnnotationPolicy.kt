package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.CommentStatus
import com.tosin.docprocessor.domain.document.model.DocumentRange

/**
 * Pure-Kotlin policy for rich comment and note (footnote/endnote) edits.
 * Field and bookmark edits already live in [RichDocumentEditingEngine]
 * (`UpdateRichField`/`InsertRichField`/`DeleteRichField`, `AddRichBookmark`/`RemoveRichBookmark`).
 */
object RichAnnotationPolicy {

    fun addComment(store: RichDocumentStore, comment: CommentDefinition): DocumentEditResult =
        commit(store, "comment-add-${comment.id}", "Add comment", UpsertRichComment(comment))

    fun updateComment(
        store: RichDocumentStore,
        comment: CommentDefinition
    ): DocumentEditResult = commit(store, "comment-update-${comment.id}", "Update comment", UpsertRichComment(comment))

    fun resolveComment(store: RichDocumentStore, commentId: String): DocumentEditResult {
        val existing = store.document.comments[commentId]
            ?: return DocumentEditResult.Failure("Comment not found")
        return updateComment(store, existing.copy(status = CommentStatus.RESOLVED))
    }

    fun removeComment(store: RichDocumentStore, commentId: String): DocumentEditResult =
        commit(store, "comment-remove-$commentId", "Remove comment", RemoveRichComment(commentId))

    /**
     * Authors a comment range: registers [comment] (when absent) and marks
     * [range] with comment boundary/reference markers in one transaction.
     */
    fun addCommentRange(
        store: RichDocumentStore,
        comment: CommentDefinition,
        range: DocumentRange
    ): DocumentEditResult {
        val operations = buildList {
            if (comment.id !in store.document.comments) add(UpsertRichComment(comment))
            add(AddRichCommentRange(comment.id, range))
        }
        return store.commit(
            DocumentTransaction(
                id = TransactionId("rich-comment-range-${comment.id}-${System.nanoTime()}"),
                revisionBefore = store.revision,
                operations = operations,
                label = "Add comment range"
            )
        )
    }

    /** Removes the range markers for [commentId] (definition kept). */
    fun removeCommentRange(store: RichDocumentStore, commentId: String): DocumentEditResult =
        commit(store, "comment-range-remove-$commentId", "Remove comment range", RemoveRichCommentRange(commentId))

    fun updateNoteBody(store: RichDocumentStore, noteId: String, block: BlockNode): DocumentEditResult =
        commit(store, "note-update-$noteId", "Update note", UpdateRichNote(noteId, block))

    private fun commit(
        store: RichDocumentStore,
        idSuffix: String,
        label: String,
        operation: DocumentOperation
    ): DocumentEditResult = store.commit(
        DocumentTransaction(
            id = TransactionId("rich-$idSuffix-${System.nanoTime()}"),
            revisionBefore = store.revision,
            label = label,
            operations = listOf(operation)
        )
    )
}
