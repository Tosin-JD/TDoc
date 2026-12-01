package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.TocEntry
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element

/**
 * Maps the simple ODF block kinds: paragraphs, headings, indexes and
 * definition lists. Unknown shapes fall back to [captureOpaqueBlock].
 */
internal class OdfParagraphMapper(
    private val context: OdfMapContext,
    private val inlineMapper: OdfInlineMapper
) {

    fun paragraph(element: Element): BlockNode {
        val style = context.styles.paragraphStyle(element.attrNs(Ns.TEXT, "style-name"))
        val baseRun = style.defaultRunStyle ?: TextStyle()
        return BlockNode.Paragraph(
            inlines = inlineMapper.parse(element, baseRun),
            style = style,
            listMarker = null,
            anchor = SourceAnchor(context.part, "text:p")
        )
    }

    fun heading(element: Element): BlockNode {
        val style = context.styles.paragraphStyle(element.attrNs(Ns.TEXT, "style-name"))
        val level = (element.attrNs(Ns.TEXT, "outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 6)
        val baseRun = style.defaultRunStyle ?: TextStyle()
        return BlockNode.Heading(
            inlines = inlineMapper.parse(element, baseRun),
            level = level,
            style = style.copy(outlineLevel = level),
            anchor = SourceAnchor(context.part, "text:h")
        )
    }

    fun indexBlock(element: Element): BlockNode.IndexBlock {
        val kind = when {
            element.matchesNs(Ns.TEXT, "alphabetical-index") -> IndexKind.ALPHABETICAL
            element.matchesNs(Ns.TEXT, "illustration-index") -> IndexKind.ILLUSTRATION
            element.matchesNs(Ns.TEXT, "table-index") -> IndexKind.TABLE_INDEX
            element.matchesNs(Ns.TEXT, "object-index") -> IndexKind.OBJECT
            element.matchesNs(Ns.TEXT, "user-index") -> IndexKind.USER
            element.matchesNs(Ns.TEXT, "bibliography") -> IndexKind.BIBLIOGRAPHY
            else -> IndexKind.TABLE_OF_CONTENTS
        }
        val titleContainer = element.descendantsNs(Ns.TEXT, "index-title").firstOrNull()
        val title = titleContainer?.descendantsNs(Ns.TEXT, "p")?.firstOrNull()
            ?.textContent?.trim()?.takeIf { it.isNotEmpty() }
        val entries = element.descendantsNs(Ns.TEXT, "index-entry")
            .mapNotNull { entry ->
                val text = entry.descendantsNs(Ns.TEXT, "index-entry-text")
                    .joinToString("") { it.textContent.orEmpty() }
                    .ifBlank { entry.textContent.orEmpty() }
                    .trim()
                text.takeIf { it.isNotEmpty() }
            }
        return BlockNode.IndexBlock(
            kind,
            title = title,
            entries = entries.map { TocEntry(it) },
            textEntries = entries,
            anchor = SourceAnchor(context.part, "text:index")
        )
    }

    /**
     * Maps `text:definition-list`; lists without well-formed definitions are
     * preserved verbatim rather than emitted empty.
     */
    fun definitionList(
        element: Element,
        depth: Int,
        parseBlocks: (Element, Int) -> List<BlockNode>
    ): BlockNode {
        val items = element.elementsNs(Ns.TEXT, "definition").mapNotNull { definition ->
            val term = definition.firstNs(Ns.TEXT, "term")
            val body = definition.elementsNs(Ns.TEXT, "definition").firstOrNull()
            if (term == null || body == null) return@mapNotNull null
            val termBlock = BlockNode.Paragraph(
                inlines = inlineMapper.parse(term, TextStyle()),
                anchor = SourceAnchor(context.part, "text:term")
            )
            val bodyBlocks = parseBlocks(body, depth + 1)
            BlockNode.ListItem(
                blocks = listOf(termBlock) + bodyBlocks,
                anchor = SourceAnchor(context.part, "text:definition")
            )
        }
        if (items.isEmpty()) return captureOpaqueBlock(context, element)
        return BlockNode.ListBlock(
            kind = ListKind.UNORDERED,
            items = items,
            anchor = SourceAnchor(context.part, "text:definition-list")
        )
    }
}

/** Records a diagnostic and preserves an element the mapper does not model. */
internal fun captureOpaqueBlock(context: OdfMapContext, element: Element): BlockNode {
    val local = element.localName ?: element.nodeName
    context.diagnostics.preserve("${element.prefix ?: "odf"}:$local", "block")
    return BlockNode.Opaque(
        OpaqueFragmentCapture.capture(element, SourceAnchor(context.part, local), "unmapped block")
    )
}
