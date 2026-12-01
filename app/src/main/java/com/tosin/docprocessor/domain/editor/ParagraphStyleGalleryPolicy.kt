package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.ParagraphTabStop
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.formatting.BidiPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/** Paragraph style gallery entries and application (WF-E16). */
object ParagraphStyleGalleryPolicy {

    data class Entry(
        val id: String,
        val name: String,
        val style: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
    )

    fun entries(document: ParsedDocument?): List<Entry> {
        val catalogue = document?.styles ?: return builtinEntries()
        val named = catalogue.paragraphStyles.entries
            .mapNotNull { (id, style) ->
                val styleId = style.styleId ?: id
                Entry(id = styleId, name = style.styleName ?: id, style = style.copy(styleId = styleId))
            }
            .sortedWith(compareBy<Entry> { headingRank(it) }.thenBy { it.name.lowercase() })
        if (named.isNotEmpty()) return named.take(40)
        return builtinEntries()
    }

    private fun headingRank(entry: Entry): Int {
        val level = entry.style.outlineLevel ?: return Int.MAX_VALUE
        return if (entry.id.startsWith("Heading", true)) level else level + 100
    }

    private fun builtinEntries(): List<Entry> {
        val headings = (1..9).map { level ->
            Entry(
                id = "Heading$level",
                name = "Heading $level",
                style = com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    styleId = "Heading$level",
                    styleName = "Heading $level",
                    alignment = TextAlignment.START,
                    outlineLevel = level - 1,
                    keepNext = true,
                    spaceBeforePoints = if (level == 1) 12.0 else 6.0,
                    spaceAfterPoints = 6.0
                )
            )
        }
        val base = listOf(
            Entry(
                "Normal",
                "Normal",
                com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    styleId = "Normal",
                    styleName = "Normal"
                )
            ),
            Entry(
                "Title",
                "Title",
                com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    styleId = "Title",
                    styleName = "Title",
                    alignment = TextAlignment.CENTER,
                    spaceBeforePoints = 12.0,
                    spaceAfterPoints = 6.0,
                    lineSpacing = 1.15,
                    lineSpacingRule = "auto"
                )
            ),
            Entry(
                "Subtitle",
                "Subtitle",
                com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    styleId = "Subtitle",
                    styleName = "Subtitle",
                    alignment = TextAlignment.CENTER,
                    spaceAfterPoints = 12.0,
                    lineSpacing = 1.15,
                    lineSpacingRule = "auto"
                )
            ),
            Entry(
                "Quote",
                "Quote",
                com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    styleId = "Quote",
                    styleName = "Quote",
                    indentationStartPoints = 36.0,
                    indentationEndPoints = 36.0,
                    spaceBeforePoints = 6.0,
                    spaceAfterPoints = 6.0
                )
            ),
            Entry(
                "ListParagraph",
                "List Paragraph",
                com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    styleId = "ListParagraph",
                    styleName = "List Paragraph"
                )
            )
        )
        return base + headings
    }

    /** Applies [entry] to paragraph-like elements at [indices] (style props copied, WF-E16 v1). */
    fun apply(
        elements: List<DocumentElement>,
        indices: Set<Int>,
        entry: Entry
    ): List<DocumentElement> {
        if (indices.isEmpty()) return elements
        val internal = toInternal(entry.style)
        return elements.mapIndexed { index, element ->
            if (index !in indices || !ParagraphSelectionPolicy.isFormattable(element)) return@mapIndexed element
            ParagraphSelectionPolicy.withStyle(element, internal)
        }
    }

    fun toInternal(style: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle): ParagraphStyle {
        val rule = when (style.lineSpacingRule?.lowercase()) {
            "auto" -> LineSpacingRule.AUTO
            "atleast" -> LineSpacingRule.AT_LEAST
            else -> if (style.lineSpacing != null) LineSpacingRule.EXACT else null
        }
        return ParagraphStyle(
            styleId = style.styleId,
            styleName = style.styleName,
            alignment = when (style.alignment) {
                TextAlignment.END -> ParagraphAlignment.END
                TextAlignment.CENTER -> ParagraphAlignment.CENTER
                TextAlignment.JUSTIFIED -> ParagraphAlignment.JUSTIFIED
                TextAlignment.DISTRIBUTED -> ParagraphAlignment.DISTRIBUTED
                else -> ParagraphAlignment.START
            },
            indentation = ParagraphIndentation(
                left = style.indentationStartPoints?.times(20)?.toInt(),
                right = style.indentationEndPoints?.times(20)?.toInt(),
                firstLine = style.firstLineIndentPoints?.times(20)?.toInt(),
                hanging = style.hangingIndentPoints?.times(20)?.toInt()
            ),
            spacing = ParagraphSpacing(
                before = style.spaceBeforePoints?.times(20)?.toInt(),
                after = style.spaceAfterPoints?.times(20)?.toInt(),
                line = style.lineSpacing?.let { value ->
                    when (rule) {
                        LineSpacingRule.AUTO -> Math.round(value * 240.0).toInt()
                        else -> Math.round(value * 20.0).toInt()
                    }
                },
                lineRule = rule,
                contextualSpacing = style.contextualSpacing,
                beforeAutospacing = style.beforeAutospacing,
                afterAutospacing = style.afterAutospacing
            ),
            tabs = style.tabs.map {
                ParagraphTabStop(
                    position = (it.positionPoints * 20).toInt(),
                    alignment = it.alignment,
                    leader = it.leader
                )
            },
            borders = style.borders,
            shading = style.shading,
            outlineLevel = style.outlineLevel,
            isHeading = style.outlineLevel != null,
            headingLevel = style.outlineLevel?.plus(1),
            pageBreakBefore = style.pageBreakBefore == true,
            keepWithNext = style.keepNext == true,
            keepLinesTogether = style.keepLines == true,
            widowControl = style.widowControl ?: true,
            contextualSpacing = style.contextualSpacing == true,
            beforeAutospacing = style.beforeAutospacing == true,
            afterAutospacing = style.afterAutospacing == true,
            direction = BidiPolicy.parse(style.direction),
            autoHyphenate = style.autoHyphenate == true,
            hyphenationZone = style.hyphenationZonePoints?.times(20)?.toInt()
        )
    }
}
