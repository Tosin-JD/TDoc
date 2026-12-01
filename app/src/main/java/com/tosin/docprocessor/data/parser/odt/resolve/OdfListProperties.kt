package com.tosin.docprocessor.data.parser.odt.resolve

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel
import com.tosin.docprocessor.domain.document.model.style.ListNumberingTemplates
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.w3c.dom.Element

/** Parses ODF list styles, including legal numbering and Wingdings glyphs. */
object OdfListProperties {

    /** Reads bullet and number levels from [styleElement] into [ListStyle]. */
    fun parse(styleElement: Element): ListStyle {
        val levels = linkedMapOf<Int, ListLevel>()
        var kind = ListKind.UNORDERED
        val bullet = styleElement.elementsNs(Ns.TEXT, "list-level-style-bullet")
        val numbered = styleElement.elementsNs(Ns.TEXT, "list-level-style-number")
        bullet.forEach { level ->
            val index = level.attrNs(Ns.TEXT, "level")?.toIntOrNull() ?: return@forEach
            val props = level.firstNs(Ns.TEXT, "list-level-properties")
            val char = props?.attrNs(Ns.TEXT, "bullet-char") ?: level.attrNs(Ns.TEXT, "bullet-char")
            val (font, size) = markerFont(level, props)
            val glyph = normalizedGlyph(char, font)
            levels[index] = ListLevel(
                level = index,
                format = "bullet",
                levelText = glyph ?: char,
                bulletChar = glyph ?: char,
                indentPoints = Units.parseOdfLength(props?.attrNs(Ns.FO, "text-indent")),
                bulletFont = font,
                bulletSizePoints = size
            )
        }
        numbered.forEach { level ->
            kind = ListKind.ORDERED
            val index = level.attrNs(Ns.TEXT, "level")?.toIntOrNull() ?: return@forEach
            val format = level.attrNs(Ns.TEXT, "num-format")
            val props = level.firstNs(Ns.TEXT, "list-level-properties")
            // Real ODF puts num-prefix/num-suffix on the level element itself;
            // tolerate the properties-node variant some producers emit.
            val prefix = level.attrNs(Ns.STYLE, "num-prefix")
                ?: props?.attrNs(Ns.STYLE, "num-prefix").orEmpty()
            val suffix = level.attrNs(Ns.STYLE, "num-suffix")
                ?: props?.attrNs(Ns.STYLE, "num-suffix").orEmpty()
            val authoredText = if (prefix.contains('%')) {
                // Legal definitions often spell out every placeholder in the
                // prefix; do not append a duplicate level placeholder.
                prefix + suffix
            } else {
                // ODF substitutes the level's own 1-based number: %1, %2, …
                "$prefix%$index$suffix"
            }
            val isLegal = ListNumberingTemplates.isLegalText(authoredText)
            val levelText = if (isLegal) {
                ListNumberingTemplates.legalLevelText(authoredText, index - 1)
            } else authoredText
            val (font, size) = markerFont(level, props)
            levels[index] = ListLevel(
                level = index,
                format = format,
                levelText = levelText,
                start = level.attrNs(Ns.TEXT, "start-value")?.toIntOrNull(),
                indentPoints = Units.parseOdfLength(props?.attrNs(Ns.FO, "text-indent")),
                bulletFont = font,
                bulletSizePoints = size,
                isLegal = isLegal,
                suffix = suffix.takeIf { it.isNotBlank() }
                    ?: ListNumberingTemplates.suffix(levelText, format)
            )
        }
        return ListStyle(
            styleId = styleElement.attrNs(Ns.STYLE, "name"),
            styleName = styleElement.attrNs(Ns.STYLE, "name"),
            levels = levels,
            kind = kind
        )
    }

    private fun markerFont(level: Element, props: Element?): Pair<String?, Double?> {
        val textProps = level.firstNs(Ns.STYLE, "text-properties")
            ?: props?.firstNs(Ns.STYLE, "text-properties")
        val font = textProps?.attrNs(Ns.FO, "font-family")?.substringBefore(',')?.trim()
            ?: textProps?.attrNs(Ns.STYLE, "font-name")?.substringBefore(',')?.trim()
        return font to Units.parseOdfLength(textProps?.attrNs(Ns.FO, "font-size"))
    }

    /** Wingdings checkbox glyphs are normalised to the Unicode box glyphs. */
    private fun normalizedGlyph(text: String?, font: String?): String? {
        if (text == null) return null
        if (font?.contains("wingdings", ignoreCase = true) == true) {
            return when (text) {
                "§" -> "☑"
                "¨" -> "☐"
                else -> text
            }
        }
        return text
    }
}
