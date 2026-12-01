package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import java.util.IdentityHashMap

/** One HTML list unit: a marker plus the already-rendered content of its item. */
internal data class HtmlUnit(
    val marker: ListMarker,
    val identity: String,
    val ordered: Boolean,
    val type: String?,
    val start: Int?,
    val literal: String?,
    val content: String
)

/** Per-document marker identities and their resolved HTML list attributes. */
internal class HtmlPlan {
    val identityByMarker = IdentityHashMap<ListMarker, String>()
    val orderedByIdentity = linkedMapOf<String, Boolean>()
    val typeByIdentity = linkedMapOf<String, String?>()
    val startByIdentity = linkedMapOf<String, Int?>()
    val synthesized = IdentityHashMap<BlockNode.ListItem, ListMarker>()
}

private class HtmlNode(val level: Int, val unit: HtmlUnit) {
    val children = mutableListOf<HtmlNode>()
}

/** Resolves list markers into HTML identities, nesting and `ol`/`ul` attributes. */
internal class HtmlListPlanner(private val support: HtmlStyleEscapeSupport) {

    /** Builds a plan from every marker reachable in [document]. */
    fun buildPlan(document: ParsedDocument): HtmlPlan {
        val plan = HtmlPlan()
        val raw = mutableListOf<Pair<ListMarker, String>>()
        var syntheticCounter = 0

        fun add(marker: ListMarker, fallback: String) {
            val base = marker.numId?.takeIf { it.isNotBlank() } ?: fallback
            val identity = if (marker.isCheckbox && marker.isChecked) "$base#checked" else base
            raw += marker to identity
        }

        lateinit var visitInline: (InlineNode) -> Unit
        lateinit var visitBlock: (BlockNode) -> Unit
        visitInline = { node ->
            when (node) {
                is InlineNode.TextBox -> node.blocks.forEach(visitBlock)
                is InlineNode.Span -> node.children.forEach(visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(visitInline)
                is InlineNode.Revision -> node.children.forEach(visitInline)
                is InlineNode.ContentControl -> node.children.forEach(visitInline)
                is InlineNode.Field -> node.result.forEach(visitInline)
                is InlineNode.Ruby -> (node.base + node.rubyText).forEach(visitInline)
                else -> Unit
            }
        }
        visitBlock = { node ->
            when (node) {
                is BlockNode.Paragraph -> {
                    node.listMarker?.let { add(it, "auto:paragraph:${syntheticCounter++}") }
                    node.inlines.forEach(visitInline)
                }

                is BlockNode.ListBlock -> {
                    val group = "auto:list:${syntheticCounter++}"
                    node.items.forEach { item ->
                        val marker = item.marker ?: synthesizeMarker(node).also { plan.synthesized[item] = it }
                        add(marker, marker.numId?.takeIf { it.isNotBlank() } ?: group)
                        item.blocks.forEach(visitBlock)
                    }
                }

                is BlockNode.ListItem -> {
                    node.marker?.let { add(it, "auto:item:${syntheticCounter++}") }
                    node.blocks.forEach(visitBlock)
                }

                is BlockNode.Table -> node.rows.forEach { row ->
                    row.cells.forEach { cell -> cell.blocks.forEach(visitBlock) }
                }

                is BlockNode.TextBox -> node.blocks.forEach(visitBlock)
                is BlockNode.NoteBody -> node.blocks.forEach(visitBlock)
                is BlockNode.RevisionBlock -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        document.blocks.forEach(visitBlock)

        val byIdentity = linkedMapOf<String, MutableList<ListMarker>>()
        raw.forEach { (marker, identity) -> byIdentity.getOrPut(identity) { mutableListOf() } += marker }
        byIdentity.forEach { (identity, markers) ->
            val template = markers.minByOrNull { it.level.coerceIn(0, 8) }!!
            val numberFormat = ListNumberFormat.fromName(template.format)
            val ordered = template.ordered && numberFormat.isOrdered && !template.isCheckbox
            plan.orderedByIdentity[identity] = ordered
            plan.typeByIdentity[identity] = if (ordered) htmlListType(numberFormat) else null
            plan.startByIdentity[identity] = template.startOverride ?: if (template.restart) 1 else null
        }
        raw.forEach { (marker, identity) -> plan.identityByMarker[marker] = identity }
        return plan
    }

    /** Creates a list marker for items that carry no explicit marker. */
    internal fun synthesizeMarker(list: BlockNode.ListBlock): ListMarker {
        val ordered = list.kind != ListKind.UNORDERED
        val first = list.style.levels[0]
        val format =
            first?.format ?: if (ordered) ListNumberFormat.DECIMAL.storageName else ListNumberFormat.BULLET.storageName
        return ListMarker(
            text = null,
            level = 0,
            ordered = ordered,
            numId = list.style.styleId,
            format = format,
            levelText = first?.levelText ?: first?.bulletChar,
            startOverride = first?.start,
            bulletFont = first?.bulletFont,
            bulletSizePoints = null,
            templateId = null,
            isLegal = first?.isLegal == true,
            isCheckbox = false,
            isChecked = false,
            restart = false,
            continueFromListId = null,
            suffix = "."
        )
    }

    /** Maps an ordered numbering format to the HTML `type` attribute. */
    internal fun htmlListType(format: ListNumberFormat): String? = when (format) {
        ListNumberFormat.DECIMAL, ListNumberFormat.DECIMAL_ZERO, ListNumberFormat.ORDINAL_TEXT -> "1"
        ListNumberFormat.LOWER_LETTER -> "a"
        ListNumberFormat.UPPER_LETTER -> "A"
        ListNumberFormat.LOWER_ROMAN -> "i"
        ListNumberFormat.UPPER_ROMAN -> "I"
        ListNumberFormat.BULLET, ListNumberFormat.NONE -> null
    }

    /**
     * Returns the list units contributed by [block], using the supplied renderers
     * for paragraph and nested-item content so this planner never calls back
     * into the block emitter's constructor.
     */
    internal fun unitsFor(
        block: BlockNode,
        plan: HtmlPlan,
        paragraph: (BlockNode.Paragraph) -> String,
        children: (List<BlockNode>) -> String
    ): List<HtmlUnit> = when (block) {
        is BlockNode.Paragraph -> block.listMarker?.let {
            listOf(markerUnit(it, paragraph(block), plan))
        }.orEmpty()

        is BlockNode.ListBlock -> block.items.map { item ->
            val marker = item.marker ?: plan.synthesized[item] ?: synthesizeMarker(block)
            markerUnit(marker, children(item.blocks), plan)
        }

        is BlockNode.ListItem -> block.marker?.let {
            listOf(markerUnit(it, children(block.blocks), plan))
        }.orEmpty()

        else -> emptyList()
    }

    /** Resolves a marker's identity and HTML attributes against [plan]. */
    internal fun markerUnit(marker: ListMarker, content: String, plan: HtmlPlan): HtmlUnit {
        val identity = plan.identityByMarker[marker] ?: marker.numId.orEmpty()
        return HtmlUnit(
            marker = marker,
            identity = identity,
            ordered = plan.orderedByIdentity[identity] ?: marker.ordered,
            type = plan.typeByIdentity[identity],
            start = plan.startByIdentity[identity],
            literal = if (marker.isCheckbox) if (marker.isChecked) "☑" else "☐" else null,
            content = content
        )
    }

    /** Renders grouped units as nested `ol`/`ul` markup. */
    fun renderHtmlList(units: List<HtmlUnit>): String {
        val roots = mutableListOf<HtmlNode>()
        val stack = mutableListOf<HtmlNode>()
        units.forEach { unit ->
            val level = unit.marker.level.coerceIn(0, 8)
            val node = HtmlNode(level, unit)
            while (stack.isNotEmpty() && stack.last().level >= level) stack.removeAt(stack.lastIndex)
            if (stack.isEmpty()) roots += node else stack.last().children += node
            stack += node
        }
        return renderHtmlNodes(roots)
    }

    private fun renderHtmlNodes(nodes: List<HtmlNode>): String {
        if (nodes.isEmpty()) return ""
        val first = nodes.first().unit
        val tag = if (first.ordered) "ol" else "ul"
        return buildString {
            append('<').append(tag)
            if (first.ordered) {
                first.start?.let { append(" start=\"").append(it).append('"') }
                first.type?.takeIf { it != "1" }?.let { append(" type=\"").append(it).append('"') }
            }
            append(">\n")
            nodes.forEach { node ->
                append("<li>")
                node.unit.literal?.let { append(support.escapeText(it)).append(' ') }
                append(node.unit.content)
                if (node.children.isNotEmpty()) append(renderHtmlNodes(node.children))
                append("</li>\n")
            }
            append("</").append(tag).append(">\n")
        }
    }
}
