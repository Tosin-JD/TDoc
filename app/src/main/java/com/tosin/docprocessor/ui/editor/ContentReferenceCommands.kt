package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.CrossReferencePolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind

/**
 * Edits captions, cross-references, notes and citations and hosts their sheets.
 */
class ContentReferenceCommands(
    private val session: EditorSession,
    private val support: RichDocumentSupport
) {
    fun captionTargets(): List<CaptionTarget> {
        val out = mutableListOf<CaptionTarget>()
        var ordinal = 0
        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Figure -> out += CaptionTarget(
                    ordinal++, "Figure",
                    BlockTreeMapper.inlineText(block.caption), block.anchorName
                )

                is BlockNode.Table -> {
                    out += CaptionTarget(
                        ordinal++, "Table",
                        BlockTreeMapper.inlineText(block.caption), block.anchorName
                    )
                    block.rows.forEach { row ->
                        row.cells.forEach { cell -> cell.blocks.forEach(::visitBlock) }
                    }
                }

                is BlockNode.Equation -> out += CaptionTarget(
                    ordinal++, "Equation",
                    BlockTreeMapper.inlineText(block.caption), block.anchorName
                )

                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks.forEach(::visitBlock)
        return out
    }

    /** Sets the caption text of the [ordinal]-th captionable block (WF-L11). */
    fun setCaption(ordinal: Int, text: String) {
        val inlines = support.textToInlines(text)
        var seen = -1
        support.mutateRichDocument("set caption") { doc ->
            fun mapBlock(block: BlockNode): BlockNode = when (block) {
                is BlockNode.Figure -> {
                    seen++
                    if (seen == ordinal) block.copy(caption = inlines) else block
                }

                is BlockNode.Table -> {
                    seen++
                    val updated = if (seen == ordinal) block.copy(caption = inlines) else block
                    updated.copy(
                        rows = updated.rows.map { row ->
                            row.copy(
                                cells = row.cells.map { cell ->
                                    cell.copy(blocks = cell.blocks.map(::mapBlock))
                                }
                            )
                        }
                    )
                }

                is BlockNode.Equation -> {
                    seen++
                    if (seen == ordinal) block.copy(caption = inlines) else block
                }

                is BlockNode.ListBlock -> block.copy(
                    items = block.items.map { it.copy(blocks = it.blocks.map(::mapBlock)) }
                )

                is BlockNode.ListItem -> block.copy(blocks = block.blocks.map(::mapBlock))
                is BlockNode.TextBox -> block.copy(blocks = block.blocks.map(::mapBlock))
                is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map(::mapBlock))
                is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map(::mapBlock))
                else -> block
            }
            doc.copy(blocks = doc.blocks.map(::mapBlock))
        }
    }

    fun crossReferenceTargets(): List<CrossReferencePolicy.Target> =
        CrossReferencePolicy.targetsOf(
            session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks
        )

    /** Inserts a cross-reference at the active paragraph (WF-L12). */
    fun insertCrossReference(
        target: CrossReferencePolicy.Target,
        displayText: String? = null,
        includesPageNumber: Boolean = true,
        includeHyperlink: Boolean = true
    ) {
        support.mutateRichDocument("insert cross-reference") { doc ->
            val node = CrossReferencePolicy.generateFor(
                referenceKind = target.kind,
                targetAnchor = target.anchorName,
                blocks = doc.blocks,
                displayText = displayText?.takeIf { it.isNotBlank() },
                includesPageNumber = includesPageNumber,
                includeHyperlink = includeHyperlink
            )
            val activeText = support.activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(doc.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, node)
            val blocks = inserted ?: (doc.blocks + BlockNode.Paragraph(listOf(node)))
            doc.copy(blocks = blocks)
        }
    }

    fun noteDescriptors(kind: NoteKind): List<NoteDescriptor> =
        session.exportAdapter.adapt(session.documentElements, session.parsedDocument).notes
            .mapNotNull { (id, body) ->
                if (body is BlockNode.NoteBody && body.kind == kind) {
                    NoteDescriptor(id, kind, BlockTreeMapper.plainBlocksText(body.blocks))
                } else null
            }
            .sortedBy { it.noteId }

    /** Inserts a note reference at the active paragraph plus an empty note body (WF-L13/L14). */
    fun insertNote(kind: NoteKind) {
        support.mutateRichDocument("insert ${kind.name.lowercase()}") { doc ->
            val noteId = "${kind.name.lowercase()}-${java.util.UUID.randomUUID()}"
            val noteBody = BlockNode.NoteBody(
                kind = kind,
                noteId = noteId,
                blocks = listOf(BlockNode.Paragraph(emptyList()))
            )
            val withBody = doc.copy(
                notes = doc.notes + (noteId to noteBody),
                noteMetadata = doc.noteMetadata + (
                        noteId to com.tosin.docprocessor.domain.document.model.NoteMetadata(
                            kind = kind, noteId = noteId
                        )
                        )
            )
            val ref = InlineNode.NoteReference(kind = kind, referenceId = noteId)
            val activeText = support.activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(withBody.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, ref)
            withBody.copy(blocks = inserted ?: (withBody.blocks + BlockNode.Paragraph(listOf(ref))))
        }
    }

    /** Replaces the body text of note [noteId] (WF-L13/L14). */
    fun updateNote(noteId: String, text: String) {
        support.mutateRichDocument("edit note") { doc ->
            val body = doc.notes[noteId] as? BlockNode.NoteBody ?: return@mutateRichDocument doc
            doc.copy(
                notes = doc.notes + (
                        noteId to body.copy(
                            blocks = listOf(BlockNode.Paragraph(support.textToInlines(text)))
                        )
                        )
            )
        }
    }

    /** Removes the note body and every reference to it (WF-L13/L14). */
    fun deleteNote(noteId: String) {
        support.mutateRichDocument("delete note") { doc ->
            doc.copy(
                notes = doc.notes - noteId,
                noteMetadata = doc.noteMetadata - noteId,
                blocks = BlockTreeMapper.removeInlines(doc.blocks) { node ->
                    node is InlineNode.NoteReference && node.referenceId == noteId
                }
            )
        }
    }

    /** Edits an existing review comment while preserving its identity and metadata. */
    fun updateComment(commentId: String, text: String) {
        support.mutateRichDocument("edit comment") { doc ->
            val comment = doc.comments[commentId] ?: return@mutateRichDocument doc
            doc.copy(comments = doc.comments + (commentId to comment.copy(
                text = text,
                blocks = listOf(BlockNode.Paragraph(support.textToInlines(text))),
                editedAt = java.time.Instant.now().toString()
            )))
        }
    }

    fun deleteComment(commentId: String) {
        support.mutateRichDocument("delete comment") { doc ->
            doc.copy(
                comments = doc.comments - commentId,
                blocks = BlockTreeMapper.removeInlines(doc.blocks) { node ->
                    (node is InlineNode.CommentBoundary && node.commentId == commentId) ||
                            (node is InlineNode.CommentReference && node.commentId == commentId)
                }
            )
        }
    }

    fun commentDescriptors(): List<com.tosin.docprocessor.domain.document.model.CommentDefinition> =
        session.parsedDocument.comments.values.sortedBy { it.id }

    /** Inserts a citation at the active paragraph (WF-L16). */
    fun insertCitation(sourceKey: String, displayText: String? = null, pageNumber: String? = null) {
        val key = sourceKey.trim()
        if (key.isEmpty()) return
        support.mutateRichDocument("insert citation") { doc ->
            val node = InlineNode.Citation(
                sourceId = key,
                sourceKey = key,
                text = displayText?.takeIf { it.isNotBlank() } ?: key,
                pageNumber = pageNumber?.takeIf { it.isNotBlank() }
            )
            val activeText = support.activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(doc.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, node)
            doc.copy(blocks = inserted ?: (doc.blocks + BlockNode.Paragraph(listOf(node))))
        }
    }

    fun openReferenceSheet(kind: ReferenceSheetKind) {
        session._uiState.value = session._uiState.value.copy(activeReferenceSheet = kind)
    }

    fun openNoteEditor(noteId: String) {
        session._uiState.value = session._uiState.value.copy(
            activeReferenceSheet = ReferenceSheetKind.NOTE,
            editingNoteId = noteId
        )
    }

    fun closeReferenceSheet() {
        session._uiState.value = session._uiState.value.copy(
            activeReferenceSheet = null,
            editingFieldOrdinal = null,
            fieldCodeDraft = "",
            fieldCodeMessage = null,
            editingNoteId = null
        )
    }
}
