package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element
import java.util.UUID

/**
 * Maps `text:note` and `office:annotation` elements and records their bodies
 * in the maps later exposed by [OdfInlineMapper.collectedNotes] and
 * [OdfInlineMapper.collectedComments].
 *
 * The block mapper is supplied lazily: `OdtDocumentParser` attaches it after
 * constructing both mappers to break the block ↔ inline cycle.
 */
internal class OdfNoteMapper(
    private val context: OdfMapContext,
    private val attachedBlockMapper: () -> OdfBlockMapper?,
    private val notes: MutableMap<String, BlockNode>,
    private val comments: MutableMap<String, CommentDefinition>
) {

    internal fun parseNote(element: Element, style: TextStyle): InlineNode {
        val id = element.attrNs(Ns.TEXT, "id") ?: UUID.randomUUID().toString()
        val kind = if (element.attrNs(Ns.TEXT, "note-class") == "endnote") NoteKind.ENDNOTE else NoteKind.FOOTNOTE
        val body = element.firstNs(Ns.TEXT, "note-body")
        val blocks = body?.let { attachedBlockMapper()?.parseBlocks(it) }
        if (blocks != null) {
            notes[id] = BlockNode.NoteBody(kind, id, blocks, SourceAnchor(context.part, "text:note-body"))
        } else {
            context.diagnostics.preserve("text:note", "inline")
        }
        return InlineNode.NoteReference(
            kind, id, SourceAnchor(context.part, "text:note", nativeId = id)
        )
    }

    internal fun parseAnnotation(element: Element): InlineNode {
        val id = element.attrNs(Ns.OFFICE, "name") ?: UUID.randomUUID().toString()
        val blocks = attachedBlockMapper()?.parseBlocks(element).orEmpty()
        comments[id] = CommentDefinition(
            id = id,
            author = element.firstNs(Ns.DC, "creator")?.textContent?.trim(),
            initials = element.firstNs(Ns.META, "creator-initial")?.textContent?.trim(),
            date = element.firstNs(Ns.DC, "date")?.textContent?.trim(),
            text = element.elementsNs(Ns.TEXT, "p").joinToString("\n") { it.textContent.orEmpty().trim() },
            blocks = blocks
        )
        return InlineNode.CommentReference(
            id, SourceAnchor(context.part, "office:annotation", nativeId = id)
        )
    }
}
