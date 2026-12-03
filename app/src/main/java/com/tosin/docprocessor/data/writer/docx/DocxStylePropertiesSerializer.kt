package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/** Converts style region and property models into WordprocessingML elements. */
internal object DocxStylePropertiesSerializer {

    private fun attr(value: String): String = XmlTextSanitizer.escapeAttribute(value)

    /** Maps a conditional table region to its OOXML element type. */
    fun regionToOoxml(region: TableRegion): String? = when (region) {
        TableRegion.FIRST_ROW -> "firstRow"
        TableRegion.LAST_ROW -> "lastRow"
        TableRegion.FIRST_COLUMN -> "firstCol"
        TableRegion.LAST_COLUMN -> "lastCol"
        TableRegion.BAND1_HORIZONTAL -> "band1Horz"
        TableRegion.BAND2_HORIZONTAL -> "band2Horz"
        TableRegion.BAND1_VERTICAL -> "band1Vert"
        TableRegion.BAND2_VERTICAL -> "band2Vert"
        TableRegion.NORTHWEST_CELL -> "nwCell"
        TableRegion.NORTHEAST_CELL -> "neCell"
        TableRegion.SOUTHWEST_CELL -> "swCell"
        TableRegion.SOUTHEAST_CELL -> "seCell"
    }

    /** Serializes one table border side. */
    fun serializeBorder(side: String, border: Border): String {
        val style = border.style ?: "single"
        val sz = border.widthPoints?.let { (it * 8).toInt() } ?: 4
        val space = border.space?.toInt() ?: 0
        val color = border.color?.removePrefix("#")?.uppercase() ?: "auto"
        return """<w:$side w:val="${attr(style)}" w:sz="$sz" w:space="$space" w:color="${attr(color)}"/>"""
    }

    /** Serializes a paragraph style's `w:pPr` contents. */
    fun serializeParagraphProperties(style: ParagraphStyle): String {
        val sb = StringBuilder()
        style.alignment?.let { align ->
            val jc = when (align) {
                TextAlignment.START -> "left"
                TextAlignment.CENTER -> "center"
                TextAlignment.END -> "right"
                TextAlignment.JUSTIFIED -> "both"
                TextAlignment.DISTRIBUTED -> "distribute"
            }
            sb.append("""<w:jc w:val="$jc"/>""")
        }

        val hasIndents = style.indentationStartPoints != null || style.indentationEndPoints != null ||
                style.firstLineIndentPoints != null || style.hangingIndentPoints != null
        if (hasIndents) {
            sb.append("<w:ind")
            style.indentationStartPoints?.let { sb.append(""" w:left="${(it * 20).toInt()}"""") }
            style.indentationEndPoints?.let { sb.append(""" w:right="${(it * 20).toInt()}"""") }
            style.firstLineIndentPoints?.let { sb.append(""" w:firstLine="${(it * 20).toInt()}"""") }
            style.hangingIndentPoints?.let { sb.append(""" w:hanging="${(it * 20).toInt()}"""") }
            sb.append("/>")
        }

        val hasSpacing = style.spaceBeforePoints != null || style.spaceAfterPoints != null || style.lineSpacing != null
        if (hasSpacing) {
            sb.append("<w:spacing")
            style.spaceBeforePoints?.let { sb.append(""" w:before="${(it * 20).toInt()}"""") }
            style.spaceAfterPoints?.let { sb.append(""" w:after="${(it * 20).toInt()}"""") }
            style.lineSpacing?.let {
                val lineVal = (it * 240).toInt()
                val lineRule = style.lineSpacingRule ?: "auto"
                sb.append(""" w:line="$lineVal" w:lineRule="$lineRule"""")
            }
            sb.append("/>")
        }

        style.outlineLevel?.let { sb.append("""<w:outlineLvl w:val="$it"/>""") }
        if (style.keepNext == true) sb.append("<w:keepNext/>")
        if (style.keepLines == true) sb.append("<w:keepLines/>")
        if (style.pageBreakBefore == true) sb.append("<w:pageBreakBefore/>")
        style.dropCap?.let { dc ->
            val kind = if (dc.kind == "margin") "margin" else "drop"
            sb.append("<w:framePr w:dropCap=\"$kind\" w:lines=\"${dc.lines.coerceIn(1, 20)}\"")
            dc.distancePoints?.let { sb.append(""" w:distance="${(it * 20).toInt()}""") }
            sb.append(" w:hAnchor=\"margin\" w:vAnchor=\"paragraph\" w:xAlign=\"left\" w:yAlign=\"top\"/>")
        }
        if (style.widowControl == true) sb.append("<w:widowControl/>")

        return sb.toString()
    }

    /** Serializes a text style's `w:rPr` contents. */
    fun serializeRunProperties(style: TextStyle): String {
        val sb = StringBuilder()
        val ascii = style.fontAscii
        val hAnsi = style.fontHAnsi ?: ascii
        if (ascii != null || hAnsi != null) {
            sb.append("<w:rFonts")
            ascii?.let { sb.append(""" w:ascii="${attr(it)}"""") }
            hAnsi?.let { sb.append(""" w:hAnsi="${attr(it)}"""") }
            style.fontEastAsia?.let { sb.append(""" w:eastAsia="${attr(it)}"""") }
            style.fontComplexScript?.let { sb.append(""" w:cs="${attr(it)}"""") }
            sb.append("/>")
        }

        if (style.bold == true) sb.append("<w:b/>")
        if (style.italic == true) sb.append("<w:i/>")

        style.underline?.let { u ->
            if (u != UnderlineKind.NONE) {
                val valStr = when (u) {
                    UnderlineKind.SINGLE -> "single"
                    UnderlineKind.DOUBLE -> "double"
                    UnderlineKind.DOTTED -> "dotted"
                    UnderlineKind.DASHED -> "dashed"
                    UnderlineKind.WAVE -> "wave"
                    UnderlineKind.WAVY_DOUBLE -> "wavyDouble"
                    UnderlineKind.NONE -> "none"
                }
                sb.append("""<w:u w:val="$valStr"/>""")
            }
        }

        if (style.strike == true) sb.append("<w:strike/>")

        style.fontSizePoints?.let { pt ->
            val halfPoints = (pt * 2).toInt()
            sb.append("""<w:sz w:val="$halfPoints"/><w:szCs w:val="$halfPoints"/>""")
        }

        style.color?.let { c ->
            val hex = c.removePrefix("#").uppercase()
            sb.append("""<w:color w:val="${attr(hex)}"/>""")
        }

        style.highlight?.let { h ->
            sb.append("""<w:highlight w:val="${attr(h.lowercase())}"/>""")
        }

        style.verticalAlign?.let { va ->
            val vStr = when (va) {
                VerticalAlign.SUPERSCRIPT -> "superscript"
                VerticalAlign.SUBSCRIPT -> "subscript"
                VerticalAlign.BASELINE -> "baseline"
            }
            sb.append("""<w:vertAlign w:val="$vStr"/>""")
        }

        return sb.toString()
    }
}
