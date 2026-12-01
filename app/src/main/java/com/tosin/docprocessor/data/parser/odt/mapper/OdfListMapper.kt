package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.ListMarkerFormatter
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListNumberingTemplates
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.w3c.dom.Element

/** Maps `text:list` trees, including numbering seeds and item markers. */
internal class OdfListMapper(private val context: OdfMapContext) {

    /** Keys already seeded into [OdfMapContext.listNumbering], per level. */
    private val seededListLevels = mutableSetOf<Pair<String, Int>>()
    private val lastListIdByLevel = mutableMapOf<Int, String>()

    /**
     * Maps one list. List items may contain arbitrary blocks, so nested content
     * is mapped back through [parseBlocks].
     */
    fun mapList(
        element: Element,
        depth: Int,
        parseBlocks: (Element, Int) -> List<BlockNode>
    ): BlockNode.ListBlock {
        val listStyle = context.styles.listStyle(element.attrNs(Ns.TEXT, "style-name"))
        val key = listStyle.styleId ?: listStyle.styleName ?: OdfBlockMapper.ODF_ANONYMOUS_LIST_KEY
        val level = (depth - 1).coerceIn(0, ListMarkerFormatter.MAX_LEVELS - 1)
        val levelDef = listStyle.levels[depth] ?: listStyle.levels.values.firstOrNull()
        val authoredStart = element.attrNs(Ns.TEXT, "start")?.toIntOrNull()
            ?: element.attrNs(Ns.TEXT, "start-value")?.toIntOrNull()
        val authoredRestart = element.attrNs(Ns.TEXT, "restart")?.let {
            it.equals("true", true) || it == "1"
        } == true
        val continueNumbering = element.attrNs(Ns.TEXT, "continue-numbering")?.let {
            it.equals("true", true) || it == "1"
        } == true
        val startOverride = authoredStart ?: levelDef?.start

        // The counter is the single source of truth for display values. Seed it
        // once here (style start or an authored text:start) instead of adding the
        // offset again in parseListItem — that used to double-apply the start.
        val seedKey = key to level
        val alreadyStarted = seededListLevels.contains(seedKey)
        val restarted = authoredRestart || authoredStart != null ||
                (!alreadyStarted && startOverride != null && startOverride != 1)
        if (restarted && !continueNumbering) {
            context.listNumbering.restart(key, level, (startOverride ?: 1) - 1)
        }
        seededListLevels += seedKey

        val previousListId = lastListIdByLevel[level]?.takeIf { it != key }
        lastListIdByLevel[level] = key
        val continueFromListId = previousListId?.takeIf { continueNumbering }

        val items = mutableListOf<BlockNode.ListItem>()
        val children = element.childNodes
        var itemIndex = 0
        for (index in 0 until children.length) {
            val child = children.item(index)
            if (child is Element && child.matchesNs(Ns.TEXT, "list-item")) {
                items += mapListItem(
                    child, listStyle, depth,
                    // Only the first item carries the authored restart.
                    restart = (authoredRestart || authoredStart != null) && itemIndex == 0,
                    startOverride = authoredStart ?: levelDef?.start,
                    continueFromListId = continueFromListId,
                    parseBlocks = parseBlocks
                )
                itemIndex++
            }
        }
        return BlockNode.ListBlock(
            kind = listStyle.kind,
            style = listStyle,
            items = items,
            anchor = SourceAnchor(context.part, "text:list")
        )
    }

    /** Maps one `text:list-item` and advances the numbering counter once. */
    internal fun mapListItem(
        item: Element,
        listStyle: ListStyle,
        depth: Int,
        restart: Boolean,
        startOverride: Int?,
        continueFromListId: String?,
        parseBlocks: (Element, Int) -> List<BlockNode>
    ): BlockNode.ListItem {
        val blocks = parseBlocks(item, depth + 1)
        val level = listStyle.levels[depth] ?: listStyle.levels.values.firstOrNull()
        val ordered = listStyle.kind == ListKind.ORDERED
        val key = listStyle.styleId ?: listStyle.styleName ?: OdfBlockMapper.ODF_ANONYMOUS_LIST_KEY
        val marker = level?.let { def ->
            // `text:start-value` on an item is an authored restart from that
            // item; seed the counter here (once) so the value is never applied
            // twice. The list-level start was already seeded in mapList.
            val itemStart = item.attrNs(Ns.TEXT, "start-value")?.toIntOrNull()
            if (itemStart != null) {
                context.listNumbering.restart(key, depth - 1, itemStart - 1)
            }
            val value = context.listNumbering.nextItem(key, depth - 1)
            val text = if (ordered) {
                ListMarkerFormatter.render(
                    template = def.levelText,
                    value = value,
                    format = ListMarkerFormatter.parseFormat(def.format),
                    levelNumber = depth
                )
            } else {
                def.bulletChar ?: def.levelText
            }
            val glyph = ListNumberingTemplates.checkboxState(def.bulletChar ?: def.levelText)
            val isLegal = def.isLegal || ListNumberingTemplates.isLegalText(def.levelText)
            val isCheckbox = glyph?.first == true
            val format = def.format ?: if (ordered) "decimal" else "bullet"
            ListMarker(
                text = text,
                level = depth - 1,
                ordered = ordered,
                numId = key,
                format = format,
                levelText = def.levelText,
                startOverride = itemStart ?: startOverride ?: def.start,
                bulletFont = def.bulletFont,
                bulletSizePoints = def.bulletSizePoints?.toFloat(),
                templateId = ListNumberingTemplates.templateId(format, isLegal, isCheckbox),
                isLegal = isLegal,
                isCheckbox = isCheckbox,
                isChecked = glyph?.second == true,
                restart = restart || itemStart != null,
                continueFromListId = continueFromListId,
                suffix = def.suffix ?: ListNumberingTemplates.suffix(def.levelText, format)
            )
        }
        return BlockNode.ListItem(blocks, marker, SourceAnchor(context.part, "text:list-item"))
    }
}
