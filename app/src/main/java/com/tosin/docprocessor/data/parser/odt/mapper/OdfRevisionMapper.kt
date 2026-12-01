package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.RevisionDetails
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import org.w3c.dom.Element

/**
 * Maps `text:tracked-changes` content into [BlockNode.RevisionBlock] nodes.
 *
 * Both canonical `text:changed-region` wrappers (with `text:id`) and the
 * simplified direct `text:insertion`/`text:deletion` children used by older
 * producers are handled. Revision children are mapped back through
 * [parseBlock] so nested paragraphs and lists keep their normal shape.
 */
internal class OdfRevisionMapper(private val context: OdfMapContext) {

    /**
     * Walks a `text:tracked-changes` container; unrecognised children are
     * preserved as opaque blocks instead of being dropped.
     */
    fun mapTrackedChanges(
        container: Element,
        depth: Int,
        parseBlock: (Element, Int) -> BlockNode?
    ): List<BlockNode> =
        container.childNodes.let { children ->
            (0 until children.length)
                .mapNotNull { children.item(it) as? Element }
                .mapNotNull { child ->
                    when {
                        child.matchesNs(Ns.TEXT, "changed-region") ->
                            mapRegion(child, depth, parseBlock)

                        child.matchesNs(Ns.TEXT, "insertion") ||
                                child.matchesNs(Ns.TEXT, "deletion") ->
                            mapChange(child, depth, parseBlock)

                        else -> {
                            context.diagnostics.warning(
                                "text:${child.localName}",
                                "Unrecognised text:tracked-changes child preserved as opaque"
                            )
                            captureOpaqueBlock(context, child)
                        }
                    }
                }
        }

    /** Canonical `text:changed-region` → [BlockNode.RevisionBlock] (WF-M2). */
    internal fun mapRegion(
        region: Element,
        depth: Int,
        parseBlock: (Element, Int) -> BlockNode?
    ): BlockNode.RevisionBlock? {
        val id = region.attrNs(Ns.TEXT, "id")
        val definition = context.changes[id]
        val change = region.elementsNs(Ns.TEXT, "insertion").firstOrNull()
            ?: region.elementsNs(Ns.TEXT, "deletion").firstOrNull()
            ?: region.elementsNs(Ns.TEXT, "format-change").firstOrNull()
        if (change == null) {
            context.diagnostics.warning(
                "text:changed-region", "changed-region without insertion/deletion/format-change child"
            )
            return null
        }
        if (id != null && definition == null) {
            context.diagnostics.warning(
                "text:changed-region", "change id '$id' has no tracked-changes definition"
            )
        }
        val info = change.firstNs(Ns.OFFICE, "change-info")
            ?: region.firstNs(Ns.OFFICE, "change-info")
        val kind = definition?.kind ?: when {
            change.matchesNs(Ns.TEXT, "deletion") -> RevisionKind.DELETION
            change.matchesNs(Ns.TEXT, "format-change") -> RevisionKind.FORMAT_CHANGE
            else -> RevisionKind.INSERTION
        }
        val author = definition?.author
            ?: info?.firstNs(Ns.DC, "creator")?.textContent?.trim()?.ifEmpty { null }
        val date = definition?.date
            ?: info?.firstNs(Ns.DC, "date")?.textContent?.trim()?.ifEmpty { null }
        val blocks = mutableListOf<BlockNode>()
        val children = change.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            if (child.matchesNs(Ns.OFFICE, "change-info")) continue
            parseBlock(child, depth + 1)?.let { blocks += it }
        }
        return BlockNode.RevisionBlock(
            kind = kind,
            author = author,
            date = date,
            blocks = blocks,
            details = RevisionDetails(
                changeId = id,
                kind = kind,
                author = author,
                date = date,
                oldValue = definition?.oldValue
                    ?: info?.firstNs(Ns.DC, "description")?.textContent?.trim()?.ifEmpty { null }
            ),
            anchor = SourceAnchor(context.part, "text:changed-region", nativeId = id)
        )
    }

    /** Simplified `text:insertion`/`text:deletion` block without a registry id. */
    internal fun mapChange(
        element: Element,
        depth: Int,
        parseBlock: (Element, Int) -> BlockNode?
    ): BlockNode.RevisionBlock {
        val info = element.firstNs(Ns.OFFICE, "change-info")
        val kind = if (element.matchesNs(Ns.TEXT, "deletion")) {
            RevisionKind.DELETION
        } else RevisionKind.INSERTION
        val author = info?.firstNs(Ns.DC, "creator")?.textContent?.trim()?.ifEmpty { null }
        val date = info?.firstNs(Ns.DC, "date")?.textContent?.trim()?.ifEmpty { null }
        val blocks = mutableListOf<BlockNode>()
        val children = element.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            // change-info metadata is consumed here, never mapped as content.
            if (child.matchesNs(Ns.OFFICE, "change-info")) continue
            parseBlock(child, depth + 1)?.let { blocks += it }
        }
        return BlockNode.RevisionBlock(
            kind = kind,
            author = author,
            date = date,
            blocks = blocks,
            details = RevisionDetails(changeId = null, kind = kind, author = author, date = date),
            anchor = SourceAnchor(context.part, "text:${element.localName}")
        )
    }
}
