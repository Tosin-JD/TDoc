package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import java.util.UUID

/**
 * Pure footnote/endnote editing helpers (WF-L13/L14). Notes are stored as
 * [BlockNode.NoteBody] blocks; references are [InlineNode.NoteReference]
 * inlines whose `referenceId` equals the body's `noteId`.
 */
object NoteEditPolicy {

    /** Result of inserting a note: the reference inline + body block. */
    data class InsertedNote(
        val reference: InlineNode.NoteReference,
        val body: BlockNode.NoteBody
    ) {
        val noteId: String get() = body.noteId
    }

    /** Creates a new note pair with a unique id. */
    fun insert(kind: NoteKind, initialText: String = ""): InsertedNote {
        val noteId = "${kind.name.lowercase()}-${UUID.randomUUID()}"
        val bodyText = initialText.ifEmpty { " " }
        return InsertedNote(
            reference = InlineNode.NoteReference(kind = kind, referenceId = noteId),
            body = BlockNode.NoteBody(
                kind = kind,
                noteId = noteId,
                blocks = listOf(
                    BlockNode.Paragraph(inlines = listOf(InlineNode.Text(bodyText)))
                )
            )
        )
    }

    /** Replaces the body text of the note with [noteId]; no-op when absent. */
    fun updateBody(
        blocks: List<BlockNode>,
        noteId: String,
        newText: String
    ): List<BlockNode> = blocks.map { block ->
        if (block is BlockNode.NoteBody && block.noteId == noteId) {
            block.copy(
                blocks = listOf(
                    BlockNode.Paragraph(inlines = listOf(InlineNode.Text(newText)))
                )
            )
        } else block
    }

    /** Removes the note body with [noteId]; references are left for the caller. */
    fun removeBody(blocks: List<BlockNode>, noteId: String): List<BlockNode> =
        blocks.filterNot { it is BlockNode.NoteBody && it.noteId == noteId }

    /** Finds the [BlockNode.NoteBody] for [noteId]. */
    fun bodyOf(blocks: List<BlockNode>, noteId: String): BlockNode.NoteBody? =
        blocks.filterIsInstance<BlockNode.NoteBody>().firstOrNull { it.noteId == noteId }

    /** Plain text of a note body for display in the edit sheet. */
    fun bodyText(body: BlockNode.NoteBody): String = body.blocks.joinToString("\n") { block ->
        when (block) {
            is BlockNode.Paragraph -> block.inlines.filterIsInstance<InlineNode.Text>()
                .joinToString("") { it.text }

            else -> ""
        }
    }
}
