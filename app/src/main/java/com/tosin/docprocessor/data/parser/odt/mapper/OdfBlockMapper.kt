package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.PageStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import org.w3c.dom.Element

/**
 * Maps block-level ODF content, dispatching on namespace + local name.
 *
 * Revision trees, lists and simple blocks are handled by focused collaborators;
 * this class owns traversal and the seeded-list key shared by list mappers.
 */
class OdfBlockMapper(
    private val context: OdfMapContext,
    private val inlineMapper: OdfInlineMapper,
    private val tableMapper: OdfTableMapper,
    private val frameMapper: OdfFrameMapper
) {
    private val revisionMapper = OdfRevisionMapper(context)
    private val listMapper = OdfListMapper(context)
    private val simpleMapper = OdfParagraphMapper(context, inlineMapper)

    internal companion object {
        /** Key for anonymous lists so siblings still share (continue) numbering. */
        const val ODF_ANONYMOUS_LIST_KEY = "odf:anonymous-list"
    }

    /** Maps every supported block child of [container], recursing into sections. */
    fun parseBlocks(container: Element, depth: Int = 1): List<BlockNode> {
        val output = mutableListOf<BlockNode>()
        val children = container.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index)
            if (child !is Element) continue
            if (child.matchesNs(Ns.TEXT, "tracked-changes")) {
                output += revisionMapper.mapTrackedChanges(child, depth, ::parseBlock)
                continue
            }
            if (child.matchesNs(Ns.TEXT, "section")) {
                val masterPageName = context.styles.masterPageForSectionStyle(
                    child.attrNs(Ns.TEXT, "style-name")
                ) ?: child.attrNs(Ns.STYLE, "master-page-name")
                if (masterPageName != null) {
                    output += BlockNode.SectionBreak(
                        style = SectionStyle(
                            masterPageName = masterPageName,
                            page = context.styles.pageStyleForMasterPage(masterPageName) ?: PageStyle()
                        ),
                        anchor = SourceAnchor(context.part, "text:section")
                    )
                }
                output += parseBlocks(child, depth)
                continue
            }
            parseBlock(child, depth)?.let { output += it }
        }
        return output
    }

    private fun parseBlock(element: Element, depth: Int): BlockNode? = when {
        element.matchesNs(Ns.TEXT, "p") -> simpleMapper.paragraph(element)
        element.matchesNs(Ns.TEXT, "h") -> simpleMapper.heading(element)
        element.matchesNs(Ns.TEXT, "list") -> listMapper.mapList(element, depth, ::parseBlocks)
        element.matchesNs(Ns.TABLE, "table") -> tableMapper.parseTable(element)
        element.matchesNs(Ns.DRAW, "frame") -> frameMapper.parseBlockFrame(element)
        element.matchesNs(Ns.DRAW, "rect") || element.matchesNs(Ns.DRAW, "ellipse") ||
                element.matchesNs(Ns.DRAW, "line") || element.matchesNs(Ns.DRAW, "custom-shape") ->
            frameMapper.parseBlockShape(element)

        element.matchesNs(Ns.TEXT, "soft-page-break") ->
            BlockNode.PageBreak(SourceAnchor(context.part, "text:soft-page-break"))

        element.matchesNs(Ns.TEXT, "insertion") || element.matchesNs(Ns.TEXT, "deletion") ->
            revisionMapper.mapChange(element, depth, ::parseBlock)

        element.matchesNs(Ns.TEXT, "definition-list") ->
            simpleMapper.definitionList(element, depth, ::parseBlocks)

        element.matchesNs(Ns.TEXT, "table-of-content") || element.matchesNs(Ns.TEXT, "alphabetical-index") ||
                element.matchesNs(Ns.TEXT, "illustration-index") || element.matchesNs(Ns.TEXT, "table-index") ||
                element.matchesNs(Ns.TEXT, "object-index") || element.matchesNs(Ns.TEXT, "user-index") ||
                element.matchesNs(Ns.TEXT, "bibliography") -> simpleMapper.indexBlock(element)

        // WF-L15: note separator between body text and the notes area.
        element.matchesNs(Ns.TEXT, "note-sep") -> BlockNode.NoteSeparator(
            kind = if (element.attrNs(Ns.TEXT, "label")
                    ?.contains("endnote", ignoreCase = true) == true
            ) {
                NoteKind.ENDNOTE
            } else {
                NoteKind.FOOTNOTE
            },
            anchor = SourceAnchor(context.part, "text:note-sep")
        )

        else -> captureOpaqueBlock(context, element)
    }
}
