package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment

internal class DocxParagraphProperties(
    private val inline: DocxInlineSerializer
) {

    fun paragraph(
        inlines: List<InlineNode>,
        style: ParagraphStyle,
        marker: ListMarker?,
        plan: DocxNumberingPlan,
        imageIds: Map<String, String>
    ): String {
        val numbering = marker?.let { plan.numIdsByMarker[it]?.let { id -> id to it.level.coerceIn(0, 8) } }
        val props = paragraphProperties(style, numbering)
            .takeIf { it.isNotEmpty() }?.let { "<w:pPr>$it</w:pPr>" }.orEmpty()
        return "<w:p>$props${inlines.joinToString("") { inline.inline(it, imageIds, plan) }}</w:p>"
    }

    fun paragraphProperties(style: ParagraphStyle, numbering: Pair<String, Int>?): String = buildString {
        style.styleId?.let { append("<w:pStyle w:val=\"${DocxXmlSupport.attr(it)}\"/>") }
        if (style.keepNext == true) append("<w:keepNext/>")
        if (style.keepLines == true) append("<w:keepLines/>")
        if (style.pageBreakBefore == true) append("<w:pageBreakBefore/>")
        style.dropCap?.let { dc ->
            val kind = if (dc.kind == "margin") "margin" else "drop"
            append("<w:framePr w:dropCap=\"$kind\" w:lines=\"${dc.lines.coerceIn(1, 20)}\"")
            dc.distancePoints?.let { append(" w:distance=\"${DocxXmlSupport.twips(it)}\"") }
            append(" w:hAnchor=\"margin\" w:vAnchor=\"paragraph\" w:xAlign=\"left\" w:yAlign=\"top\"/>")
        }
        style.widowControl?.let { append("<w:widowControl w:val=\"${if (it) "1" else "0"}\"/>") }
        numbering?.let { (numId, ilvl) ->
            append("<w:numPr><w:ilvl w:val=\"$ilvl\"/><w:numId w:val=\"${DocxXmlSupport.attr(numId)}\"/></w:numPr>")
        }
        paragraphBorders(style.borders)?.let { append("<w:pBdr>$it</w:pBdr>") }
        style.shading?.fill?.let { fill ->
            append("<w:shd w:val=\"${DocxXmlSupport.attr(style.shading.pattern ?: "clear")}\" w:fill=\"${DocxXmlSupport.attr(fill.removePrefix("#"))}\"")
            style.shading.color?.let { append(" w:color=\"${DocxXmlSupport.attr(it.removePrefix("#"))}\"") }
            append("/>")
        }
        if (style.tabs.isNotEmpty()) {
            append("<w:tabs>")
            style.tabs.forEach { tab ->
                append("<w:tab w:val=\"${DocxXmlSupport.attr(tabVal(tab.alignment))}\" w:pos=\"${DocxXmlSupport.twips(tab.positionPoints)}\"")
                tab.leader?.let { append(" w:leader=\"${DocxXmlSupport.attr(it)}\"") }
                append("/>")
            }
            append("</w:tabs>")
        }
        when (style.direction?.lowercase()) {
            "rtl" -> append("<w:bidi/>")
            "ltr" -> append("<w:bidi w:val=\"0\"/>")
        }
        spacingProperties(style)?.let { append(it) }
        indentationProperties(style)?.let { append("<w:ind$it/>") }
        if (style.contextualSpacing == true) append("<w:contextualSpacing/>")
        alignmentValue(style.alignment)?.let { append("<w:jc w:val=\"$it\"/>") }
        style.outlineLevel?.let { append("<w:outlineLvl w:val=\"${it.coerceIn(0, 8)}\"/>") }
        if (style.autoHyphenate == true) append("<w:autoHyphenation/>")
        style.hyphenationZonePoints?.let { append("<w:hyphenationZone w:val=\"${DocxXmlSupport.twips(it)}\"/>") }
    }

    private fun spacingProperties(style: ParagraphStyle): String? {
        val before = style.spaceBeforePoints?.let { DocxXmlSupport.twips(it) }
        val after = style.spaceAfterPoints?.let { DocxXmlSupport.twips(it) }
        val line = style.lineSpacing?.let { value ->
            when (style.lineSpacingRule?.lowercase()) {
                "auto" -> Math.round(value * 240.0).toInt()
                else -> DocxXmlSupport.twips(value)
            }
        }
        if (before == null && after == null && line == null &&
            style.contextualSpacing != true && style.beforeAutospacing != true &&
            style.afterAutospacing != true
        ) return null
        return buildString {
            append("<w:spacing")
            before?.let { append(" w:before=\"$it\"") }
            after?.let { append(" w:after=\"$it\"") }
            line?.let {
                append(" w:line=\"$it\"")
                append(" w:lineRule=\"${lineRuleValue(style.lineSpacingRule)}\"")
            }
            if (style.contextualSpacing == true) append(" w:contextualSpacing=\"1\"")
            if (style.beforeAutospacing == true) append(" w:beforeAutospacing=\"1\"")
            if (style.afterAutospacing == true) append(" w:afterAutospacing=\"1\"")
            append("/>")
        }
    }

    private fun indentationProperties(style: ParagraphStyle): String? {
        val left = style.indentationStartPoints?.let { DocxXmlSupport.twips(it) }
        val right = style.indentationEndPoints?.let { DocxXmlSupport.twips(it) }
        val first = style.firstLineIndentPoints?.let { DocxXmlSupport.twips(it) }
        val hanging = style.hangingIndentPoints?.let { DocxXmlSupport.twips(it) }
        if (left == null && right == null && first == null && hanging == null) return null
        return buildString {
            left?.let { append(" w:left=\"$it\"") }
            right?.let { append(" w:right=\"$it\"") }
            first?.let { append(" w:firstLine=\"$it\"") }
            hanging?.let { append(" w:hanging=\"$it\"") }
        }
    }

    private fun paragraphBorders(borders: List<Border>): String? {
        if (borders.isEmpty()) return null
        val sides = listOf("top", "left", "bottom", "right")
        return borders.take(4).mapIndexed { index, border ->
            val style = border.style?.takeUnless { it.equals("none", true) || it.equals("nil", true) } ?: "single"
            val size = ((border.widthPoints ?: 0.5) * 8).toInt().coerceIn(1, 96)
            val space = border.space?.let { DocxXmlSupport.twips(it) } ?: 0
            val color = border.color?.removePrefix("#") ?: "auto"
            "<w:${sides[index]} w:val=\"${DocxXmlSupport.attr(style)}\" w:sz=\"$size\" w:space=\"$space\" w:color=\"${DocxXmlSupport.attr(color)}\"/>"
        }.joinToString("")
    }

    private fun alignmentValue(alignment: TextAlignment?): String? =
        when (alignment) {
            TextAlignment.START -> null
            TextAlignment.END -> "right"
            TextAlignment.CENTER -> "center"
            TextAlignment.JUSTIFIED -> "both"
            TextAlignment.DISTRIBUTED -> "distribute"
            null -> null
        }

    private fun tabVal(alignment: String?): String = when (alignment?.lowercase()) {
        "center" -> "center"
        "right", "end" -> "right"
        "decimal" -> "decimal"
        "bar" -> "bar"
        else -> "left"
    }

    private fun lineRuleValue(rule: String?): String = when (rule?.lowercase()) {
        "auto" -> "auto"
        "atleast" -> "atLeast"
        else -> "exact"
    }
}
