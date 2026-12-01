package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat

/** Deterministic literal markers for RTF, which has no structured numbering here. */
internal class RtfListPlanBuilder {

    fun build(document: ParsedDocument): RtfListPlan {
        val plan = RtfListPlan()
        val counters = linkedMapOf<String, RtfListCounterState>()
        var syntheticCounter = 0

        fun advance(state: RtfListCounterState, marker: ListMarker, identity: String) {
            val level = marker.level.coerceIn(0, 8)
            val start = marker.startOverride ?: 1
            marker.continueFromListId
                ?.takeIf { it.isNotBlank() && it != identity && it in counters }
                ?.let { source ->
                    val sourceState = counters.getValue(source)
                    sourceState.values.forEach { (sourceLevel, value) ->
                        if (sourceLevel !in state.values) state.values[sourceLevel] = value
                    }
                    state.seen.addAll(sourceState.seen)
                }
            if (level in state.seen) {
                state.values[level] = (state.values[level] ?: start) + 1
            } else {
                if (level !in state.values) state.values[level] = start
                state.seen += level
            }
            state.values.keys.filter { it > level }.forEach { state.values.remove(it) }
            state.seen.removeAll { it > level }
        }

        fun literalFor(marker: ListMarker, identity: String): String {
            val state = counters.getOrPut(identity) { RtfListCounterState() }
            advance(state, marker, identity)
            val level = marker.level.coerceIn(0, 8)

            marker.text?.takeIf { it.isNotBlank() }?.let { authored ->
                Regex("[0-9]+").findAll(authored).lastOrNull()?.value?.toIntOrNull()?.let { number ->
                    state.values[level] = number
                }
                return authored
            }
            if (marker.isCheckbox) return if (marker.isChecked) "☑" else "☐"

            val text = marker.levelText
            val value = state.values[level] ?: marker.startOverride ?: 1
            return when {
                text != null && Regex("%[1-9]").containsMatchIn(text) ->
                    Regex("%([1-9])").replace(text) { match ->
                        val placeholderLevel = match.groupValues[1].toInt() - 1
                        state.values.getOrPut(placeholderLevel) {
                            if (placeholderLevel == level) value else 1
                        }.toString()
                    }

                !text.isNullOrBlank() -> text
                else -> formatLiteral(marker, value)
            }
        }

        fun add(marker: ListMarker, fallback: String) {
            val identity = marker.numId?.takeIf { it.isNotBlank() } ?: fallback
            plan.literals[marker] = literalFor(marker, identity)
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
                        val marker = item.marker ?: synthesizedMarker(node).also {
                            plan.synthesized[item] = it
                        }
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
        document.headerFooters.forEach { story -> story.blocks.forEach(visitBlock) }
        return plan
    }

    private fun synthesizedMarker(list: BlockNode.ListBlock): ListMarker {
        val ordered = list.kind != ListKind.UNORDERED
        val first = list.style.levels[0]
        val format = first?.format
            ?: if (ordered) ListNumberFormat.DECIMAL.storageName else ListNumberFormat.BULLET.storageName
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
            suffix = first?.suffix ?: "."
        )
    }

    private fun formatLiteral(marker: ListMarker, value: Int): String {
        val suffix = marker.suffix.takeIf { it.isNotBlank() } ?: "."
        return when (ListNumberFormat.fromName(marker.format)) {
            ListNumberFormat.LOWER_LETTER -> alpha(value).lowercase() + suffix
            ListNumberFormat.UPPER_LETTER -> alpha(value) + suffix
            ListNumberFormat.LOWER_ROMAN -> roman(value).lowercase() + suffix
            ListNumberFormat.UPPER_ROMAN -> roman(value) + suffix
            ListNumberFormat.DECIMAL, ListNumberFormat.DECIMAL_ZERO,
            ListNumberFormat.ORDINAL_TEXT -> "$value$suffix"

            ListNumberFormat.BULLET, ListNumberFormat.NONE ->
                if (marker.ordered) "$value$suffix" else "•"
        }
    }

    private fun alpha(value: Int): String {
        var remaining = (value - 1).coerceAtLeast(0)
        val out = StringBuilder()
        do {
            out.append(('A'.code + remaining % 26).toChar())
            remaining = remaining / 26 - 1
        } while (remaining >= 0)
        return out.reverse().toString()
    }

    private fun roman(value: Int): String {
        var remaining = value.coerceIn(1, 3999)
        val symbols = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
            100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
        )
        return buildString {
            symbols.forEach { (amount, glyph) ->
                while (remaining >= amount) {
                    append(glyph)
                    remaining -= amount
                }
            }
        }
    }
}
