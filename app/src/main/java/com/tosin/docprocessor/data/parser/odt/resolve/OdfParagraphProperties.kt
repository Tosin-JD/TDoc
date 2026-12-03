package com.tosin.docprocessor.data.parser.odt.resolve

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.DropCap
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TabStop
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element

/** Parses ODF `style:paragraph-properties` into [ParagraphStyle]. */
object OdfParagraphProperties {

    /** Reads paragraph properties from [styleElement], including tab stops and borders. */
    fun parse(styleElement: Element): ParagraphStyle {
        val props = styleElement.firstNs(Ns.STYLE, "paragraph-properties")
            ?: return ParagraphStyle(
                styleName = styleElement.attrNs(Ns.STYLE, "name"),
                basedOn = styleElement.attrNs(Ns.STYLE, "parent-style-name"),
                next = styleElement.attrNs(Ns.STYLE, "next-style-name"),
                masterPageName = styleElement.attrNs(Ns.STYLE, "master-page-name")
            )
        val indent = Units.parseOdfLength(props.attrNs(Ns.FO, "text-indent"))
        val tabStops = props.firstNs(Ns.STYLE, "tab-stops")?.elementsNs(Ns.STYLE, "tab-stop")
            ?: props.elementsNs(Ns.STYLE, "tab-stop")
        return ParagraphStyle(
            styleName = styleElement.attrNs(Ns.STYLE, "name"),
            basedOn = styleElement.attrNs(Ns.STYLE, "parent-style-name"),
            next = styleElement.attrNs(Ns.STYLE, "next-style-name"),
            alignment = alignment(props.attrNs(Ns.FO, "text-align")),
            indentationStartPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-left")),
            indentationEndPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-right")),
            firstLineIndentPoints = indent?.takeIf { it >= 0 },
            hangingIndentPoints = indent?.takeIf { it < 0 }?.let { -it },
            spaceBeforePoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-top")),
            spaceAfterPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-bottom")),
            lineSpacing = lineSpacing(props.attrNs(Ns.FO, "line-height")),
            lineSpacingRule = lineSpacingRule(props.attrNs(Ns.FO, "line-height")),
            keepNext = boolean(props.attrNs(Ns.FO, "keep-with-next")),
            keepLines = boolean(props.attrNs(Ns.FO, "keep-together")),
            pageBreakBefore = props.attrNs(Ns.FO, "break-before")?.contains("page") == true,
            tabs = tabStops.mapNotNull { tab ->
                val position = Units.parseOdfLength(tab.attrNs(Ns.STYLE, "position")) ?: return@mapNotNull null
                TabStop(
                    positionPoints = position,
                    alignment = tab.attrNs(Ns.STYLE, "type"),
                    leader = tab.attrNs(Ns.STYLE, "leader-style")
                )
            },
            masterPageName = styleElement.attrNs(Ns.STYLE, "master-page-name")
                ?: props.attrNs(Ns.STYLE, "master-page-name"),
            shading = props.attrNs(Ns.FO, "background-color")?.let { Shading(fill = it) },
            borders = props.attrNs(Ns.FO, "border")?.let { listOf(parseBorder(it)) }.orEmpty(),
            defaultRunStyle = OdfTextProperties.parse(styleElement).let { runStyle ->
                val direction = props.attrNs(Ns.FO, "direction")
                    ?: props.attrNs(Ns.STYLE, "writing-mode")
                if (direction == null) runStyle else runStyle.copy(direction = direction)
            }.takeIf { it != TextStyle() },
            dropCap = parseDropCap(props, OdfTextProperties.parse(styleElement).fontSizePoints)
        )
    }

    private fun parseDropCap(props: Element, fontSizePoints: Double?): DropCap? {
        if (boolean(props.attrNs(Ns.STYLE, "drop-cap")) != true) return null
        val rawLength = props.attrNs(Ns.STYLE, "drop-cap-length")?.trim()
        val lengthPoints = when {
            rawLength == null -> null
            rawLength.endsWith("ch", ignoreCase = true) -> {
                // `ch` is font-relative; approximate against the style's font size at parse time.
                val count = rawLength.dropLast(2).trim().toDoubleOrNull()
                count?.let { it * (fontSizePoints ?: 11.0) }
            }
            else -> Units.parseOdfLength(rawLength)
        }
        return DropCap(
            lines = 3,
            lengthPoints = lengthPoints
        )
    }

    /** Parses an ODF border shorthand; kept public for picture-style callers. */
    fun parseBorder(value: String): Border = OdfBorderParser.parseBorder(value)

    /** Maps CSS/ODF text-align keywords to [TextAlignment]. */
    fun alignment(value: String?): TextAlignment? = when (value?.lowercase()) {
        "start", "left" -> TextAlignment.START
        "end", "right" -> TextAlignment.END
        "center" -> TextAlignment.CENTER
        "justify" -> TextAlignment.JUSTIFIED
        else -> null
    }

    private fun lineSpacing(value: String?): Double? {
        val raw = value?.trim() ?: return null
        return if (raw.endsWith("%")) raw.dropLast(1).toDoubleOrNull()?.div(100.0)
        else Units.parseOdfLength(raw)
    }

    private fun lineSpacingRule(value: String?): String? {
        val raw = value?.trim()?.lowercase() ?: return null
        if (raw.isEmpty() || raw == "normal") return null
        return if (raw.endsWith("%") || raw.toDoubleOrNull() != null) "auto" else "exact"
    }

    private fun boolean(value: String?): Boolean? = when (value?.lowercase()) {
        "always", "true" -> true
        "auto", "false" -> false
        else -> null
    }
}
