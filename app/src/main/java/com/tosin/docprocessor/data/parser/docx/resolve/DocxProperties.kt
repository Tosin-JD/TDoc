package com.tosin.docprocessor.data.parser.docx.resolve

import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.DropCap
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TabStop
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import org.w3c.dom.Element

/** Parses `w:rPr` into a domain [TextStyle]. */
object DocxRunProperties {

    fun parse(rPr: Element?): TextStyle {
        if (rPr == null) return TextStyle()
        val rFonts = rPr.wFirst("rFonts")
        val color = rPr.wFirst("color")
        return TextStyle(
            fontAscii = rFonts?.wAttr("ascii") ?: rFonts?.wAttr("asciiTheme"),
            fontHAnsi = rFonts?.wAttr("hAnsi") ?: rFonts?.wAttr("hAnsiTheme"),
            fontEastAsia = rFonts?.wAttr("eastAsia") ?: rFonts?.wAttr("eastAsiaTheme"),
            fontComplexScript = rFonts?.wAttr("cs") ?: rFonts?.wAttr("cstheme"),
            fontSizePoints = Units.halfPointsToPoints(rPr.wFirst("sz")?.wAttr("val")?.toIntOrNull()),
            bold = onOff(rPr.wFirst("b")),
            italic = onOff(rPr.wFirst("i")),
            // R-04: complex-script variants (`w:bCs`/`w:iCs`/`w:szCs`).
            boldComplexScript = onOff(rPr.wFirst("bCs")),
            italicComplexScript = onOff(rPr.wFirst("iCs")),
            fontSizeComplexScriptPoints = Units.halfPointsToPoints(
                rPr.wFirst("szCs")?.wAttr("val")?.toIntOrNull()
            ),
            underline = underline(rPr.wFirst("u")),
            underlineColor = rPr.wFirst("u")?.wAttr("color"),
            // R-05: `w:dstrike` is a distinct double strikethrough, not `w:strike`.
            strike = onOff(rPr.wFirst("strike")) ?: onOff(rPr.wFirst("dstrike")),
            strikeKind = if (onOff(rPr.wFirst("dstrike")) == true) {
                com.tosin.docprocessor.domain.document.model.style.StrikeKind.DOUBLE
            } else {
                null
            },
            verticalAlign = verticalAlign(rPr.wFirst("vertAlign")),
            color = color?.wAttr("val")?.takeUnless { it.equals("auto", true) },
            colorTheme = color?.wAttr("themeColor"),
            colorThemeTint = color?.wAttr("themeTint"),
            colorThemeShade = color?.wAttr("themeShade"),
            highlight = rPr.wFirst("highlight")?.wAttr("val"),
            shading = shadingOf(rPr.wFirst("shd")),
            caps = onOff(rPr.wFirst("caps")),
            smallCaps = onOff(rPr.wFirst("smallCaps")),
            letterSpacingPoints = Units.twipsToPoints(rPr.wFirst("spacing")?.wAttr("val")?.toIntOrNull()),
            kerningPoints = Units.halfPointsToPoints(rPr.wFirst("kern")?.wAttr("val")?.toIntOrNull()),
            positionPoints = Units.halfPointsToPoints(rPr.wFirst("position")?.wAttr("val")?.toIntOrNull()),
            language = rPr.wFirst("lang")?.wAttr("val"),
            rightToLeft = onOff(rPr.wFirst("rtl")),
            hidden = onOff(rPr.wFirst("vanish")) ?: onOff(rPr.wFirst("webHidden")),
            // R-06: text effects preserved for renderers that support them.
            shadow = onOff(rPr.wFirst("shadow")),
            outline = onOff(rPr.wFirst("outline")),
            emboss = onOff(rPr.wFirst("emboss")),
            imprint = onOff(rPr.wFirst("imprint")),
            snapToGrid = onOff(rPr.wFirst("snapToGrid"))
        )
    }

    /** ST_Underline → [UnderlineKind]; heavy variants map to their base kind (R-05). */
    fun underline(element: Element?): UnderlineKind? {
        if (element == null) return null
        return when (element.wAttr("val")?.lowercase() ?: "single") {
            "none" -> UnderlineKind.NONE
            "single", "words", "thick" -> UnderlineKind.SINGLE
            "double" -> UnderlineKind.DOUBLE
            "dotted", "dottedHeavy", "dotDash", "dotDotDash" -> UnderlineKind.DOTTED
            "dash", "dashedHeavy", "dashLong", "dashLongHeavy" -> UnderlineKind.DASHED
            "wave", "wavy", "wavyHeavy" -> UnderlineKind.WAVE
            "wavyDouble" -> UnderlineKind.WAVY_DOUBLE
            else -> UnderlineKind.SINGLE
        }
    }

    private fun verticalAlign(element: Element?): VerticalAlign? = when (element?.wAttr("val")?.lowercase()) {
        "superscript" -> VerticalAlign.SUPERSCRIPT
        "subscript" -> VerticalAlign.SUBSCRIPT
        null -> null
        else -> VerticalAlign.BASELINE
    }

    fun onOff(element: Element?): Boolean? {
        if (element == null) return null
        val value = element.wAttr("val") ?: element.getAttributeNS(
            "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "val"
        )
        return when (value.lowercase()) {
            "", "1", "true", "on" -> true
            "0", "false", "off" -> false
            else -> true
        }
    }
}

/** Parses `w:pPr` into a domain [ParagraphStyle]. */
object DocxParagraphProperties {

    fun parse(pPr: Element?): ParagraphStyle {
        if (pPr == null) return ParagraphStyle()
        val ind = pPr.wFirst("ind")
        val spacing = pPr.wFirst("spacing")
        val pStyle = pPr.wFirst("pStyle")?.wAttr("val")
        return ParagraphStyle(
            styleId = pStyle,
            alignment = alignment(pPr.wFirst("jc")?.wAttr("val")),
            indentationStartPoints = Units.twipsToPoints(
                ind?.wAttr("start")?.toIntOrNull() ?: ind?.wAttr("left")?.toIntOrNull()
            ),
            indentationEndPoints = Units.twipsToPoints(
                (ind?.wAttr("end")?.toIntOrNull() ?: ind?.wAttr("right")?.toIntOrNull())
                    ?.takeIf { it >= 0 }
            ),
            // P-02: signed values — a negative firstLine is Word's hanging
            // indent; negative start/left produces an outdent.
            firstLineIndentPoints = Units.twipsToPoints(ind?.wAttr("firstLine")?.toIntOrNull()),
            hangingIndentPoints = Units.twipsToPoints(ind?.wAttr("hanging")?.toIntOrNull()?.takeIf { it >= 0 }),
            spaceBeforePoints = Units.twipsToPoints(spacing?.wAttr("before")?.toIntOrNull()?.takeIf { it > 0 }),
            spaceAfterPoints = Units.twipsToPoints(spacing?.wAttr("after")?.toIntOrNull()?.takeIf { it > 0 }),
            lineSpacing = lineSpacing(spacing),
            // OOXML default for w:lineRule is "auto" when w:line is present but
            // the attribute is omitted; pinning it here prevents mergedWith()
            // from pairing the auto ratio value with an inherited exact/atLeast
            // rule from a base style.
            lineSpacingRule = spacing?.wAttr("line")
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
                ?.let { spacing.wAttr("lineRule") ?: "auto" },
            keepNext = DocxRunProperties.onOff(pPr.wFirst("keepNext")),
            keepLines = DocxRunProperties.onOff(pPr.wFirst("keepLines")),
            pageBreakBefore = DocxRunProperties.onOff(pPr.wFirst("pageBreakBefore")),
            widowControl = DocxRunProperties.onOff(pPr.wFirst("widowControl")),
            outlineLevel = pPr.wFirst("outlineLvl")?.wAttr("val")?.toIntOrNull(),
            tabs = parseTabs(pPr.wFirst("tabs")),
            borders = parseBorders(pPr.wFirst("pBdr")),
            shading = shadingOf(pPr.wFirst("shd")),
            defaultRunStyle = DocxRunProperties.parse(pPr.wFirst("rPr")).takeIf { it != TextStyle() },
            direction = pPr.wFirst("bidi")?.let { DocxRunProperties.onOff(it) }
                ?.let { if (it) "rtl" else "ltr" },
            // P-05: spacing/hyphenation/grid toggles.
            contextualSpacing = DocxRunProperties.onOff(pPr.wFirst("contextualSpacing")),
            beforeAutospacing = DocxRunProperties.onOff(pPr.wFirst("beforeAutospacing")),
            afterAutospacing = DocxRunProperties.onOff(pPr.wFirst("afterAutospacing")),
            autoHyphenate = DocxRunProperties.onOff(pPr.wFirst("autoHyphenate")),
            hyphenationZonePoints = Units.twipsToPoints(
                pPr.wFirst("hyphenationZone")?.wAttr("val")?.toIntOrNull()
            ),
            snapToGrid = DocxRunProperties.onOff(pPr.wFirst("snapToGrid")),
            dropCap = parseDropCap(pPr.wFirst("framePr"))
        )
    }

    private fun parseDropCap(framePr: Element?): DropCap? {
        if (framePr == null) return null
        val kind = framePr.wAttr("dropCap")?.lowercase() ?: return null
        if (kind != "drop" && kind != "margin") return null
        val lines = framePr.wAttr("lines")?.toIntOrNull()?.coerceIn(1, 20) ?: 3
        val distancePoints = Units.twipsToPoints(
            framePr.wAttr("distance")?.toIntOrNull()?.takeIf { it >= 0 }
        )
        return DropCap(
            lines = lines,
            distancePoints = distancePoints,
            kind = kind
        )
    }

    private fun lineSpacing(spacing: Element?): Double? {
        val line = spacing?.wAttr("line")?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        // OOXML default for w:lineRule is "auto" when the attribute is absent.
        val rule = spacing.wAttr("lineRule")
        return if (rule == null || rule.equals("auto", ignoreCase = true)) {
            line / 240.0
        } else {
            Units.twipsToPoints(line)
        }
    }

    private fun parseTabs(tabs: Element?): List<TabStop> {
        if (tabs == null) return emptyList()
        return tabs.w("tab").mapNotNull { tab ->
            val position = tab.wAttr("pos")?.toIntOrNull() ?: return@mapNotNull null
            TabStop(
                positionPoints = Units.twipsToPoints(position) ?: 0.0,
                alignment = tab.wAttr("val"),
                leader = tab.wAttr("leader")
            )
        }
    }

    private fun parseBorders(pBdr: Element?): List<Border> {
        if (pBdr == null) return emptyList()
        val sides = listOf("top", "left", "bottom", "right", "between", "bar")
            .flatMap { side -> pBdr.w(side).map { it to side } }
        return sides.map { (side, name) ->
            Border(
                style = side.wAttr("val"),
                widthPoints = (side.wAttr("sz")?.toIntOrNull() ?: 0) / 8.0,
                color = side.wAttr("color")?.takeUnless { it.equals("auto", true) },
                space = Units.twipsToPoints(side.wAttr("space")?.toIntOrNull()),
                side = name
            )
        }
    }

    fun alignment(value: String?): TextAlignment? = when (value?.lowercase()) {
        "start", "left" -> TextAlignment.START
        "end", "right" -> TextAlignment.END
        "center" -> TextAlignment.CENTER
        "both", "justify" -> TextAlignment.JUSTIFIED
        "distribute" -> TextAlignment.DISTRIBUTED
        else -> null
    }
}

/**
 * Parses a `w:shd` element into [Shading], retaining the theme references
 * (`themeFill`/`themeColor` + tint/shade) alongside concrete colours (R-07).
 */
internal fun shadingOf(shd: Element?): Shading? {
    if (shd == null) return null
    return Shading(
        fill = shd.wAttr("fill")?.takeUnless { it.equals("auto", true) },
        color = shd.wAttr("color")?.takeUnless { it.equals("auto", true) },
        pattern = shd.wAttr("val"),
        themeFill = shd.wAttr("themeFill")?.takeIf { it.isNotEmpty() },
        themeFillTint = shd.wAttr("themeFillTint")?.takeIf { it.isNotEmpty() },
        themeFillShade = shd.wAttr("themeFillShade")?.takeIf { it.isNotEmpty() },
        themeColor = shd.wAttr("themeColor")?.takeIf { it.isNotEmpty() },
        themeColorTint = shd.wAttr("themeColorTint")?.takeIf { it.isNotEmpty() },
        themeColorShade = shd.wAttr("themeColorShade")?.takeIf { it.isNotEmpty() }
    )
}
