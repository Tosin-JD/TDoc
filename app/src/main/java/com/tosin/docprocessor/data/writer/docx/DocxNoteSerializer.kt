package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument

internal class DocxNoteSerializer {

    /** Distinct note ids referenced in [document], in first-appearance order per kind. */
    private fun referencedNoteIds(document: ParsedDocument, kind: NoteKind): List<String> {
        val collector = NoteRefCollector(kind)
        document.blocks.forEach(collector::visitBlock)
        return collector.ids
    }

    private class NoteRefCollector(private val kind: NoteKind) {
        val ids = mutableListOf<String>()

        fun visitInline(node: InlineNode) {
            when (node) {
                is InlineNode.NoteReference -> if (node.kind == kind && node.referenceId !in ids) {
                    ids += node.referenceId
                }

                is InlineNode.Span -> node.children.forEach(::visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(::visitInline)
                is InlineNode.Revision -> node.children.forEach(::visitInline)
                is InlineNode.ContentControl -> node.children.forEach(::visitInline)
                is InlineNode.Ruby -> {
                    node.base.forEach(::visitInline)
                    node.rubyText.forEach(::visitInline)
                }

                is InlineNode.Field -> node.result.forEach(::visitInline)
                is InlineNode.TextBox -> node.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach(::visitInline)
                is BlockNode.Heading -> block.inlines.forEach(::visitInline)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.Table -> {
                    block.caption.forEach(::visitInline)
                    block.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(::visitBlock) } }
                }

                is BlockNode.Figure -> block.caption.forEach(::visitInline)
                is BlockNode.Equation -> block.caption.forEach(::visitInline)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
    }

    /**
     * `w:id` assignments for every referenced note id: ids start at 2 after the
     * three system notes, numbered in first-appearance order per kind (WF-L13/L14).
     */
    fun noteReferenceIds(
        document: ParsedDocument
    ): Map<Pair<NoteKind, String>, Int> {
        val out = mutableMapOf<Pair<NoteKind, String>, Int>()
        NoteKind.entries.forEach { kind ->
            referencedNoteIds(document, kind).forEachIndexed { index, noteId ->
                out[kind to noteId] = index + 2
            }
        }
        return out
    }

    /** `word/footnotes.xml` or `word/endnotes.xml` part, or null when empty (WF-L13–L15). */
    fun part(
        document: ParsedDocument,
        kind: NoteKind,
        imageRelationshipIds: Map<String, String>,
        noteReferenceIds: Map<Pair<NoteKind, String>, Int>,
        emitBlocks: (List<BlockNode>) -> String
    ): String? {
        val tag = if (kind == NoteKind.FOOTNOTE) "footnote" else "endnote"
        val root = if (kind == NoteKind.FOOTNOTE) "w:footnotes" else "w:endnotes"
        val byId = document.notes.values
            .filterIsInstance<BlockNode.NoteBody>()
            .filter { it.kind == kind }
            .associateBy { it.noteId }
        val ids = (referencedNoteIds(document, kind) + byId.keys)
            .distinct()
        if (ids.isEmpty()) return null
        val entries = StringBuilder()
        entries.append("""<w:$tag w:type="separator" w:id="-1"><w:p><w:r><w:separator/></w:r></w:p></w:$tag>""")
        entries.append("""<w:$tag w:type="continuationSeparator" w:id="0"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:$tag>""")
        entries.append("""<w:$tag w:type="continuationNotice" w:id="1"><w:p><w:r><w:continuationNotice/></w:r></w:p></w:$tag>""")
        ids.forEachIndexed { index, noteId ->
            val wId = noteReferenceIds[kind to noteId] ?: (index + 2)
            val body = byId[noteId]
            val content = if (body == null) "<w:p/>" else emitBlocks(body.blocks)
            entries.append("""<w:$tag w:id="$wId">$content</w:$tag>""")
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <$root xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">$entries</$root>"""
            .trimIndent()
    }
}
