package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.ParsedDocument

/** Emits the RTF font, colour, stylesheet and info destination groups. */
internal class RtfHeaderEmitter {

    fun fontTable(tables: RtfTables.Tables): String {
        val sb = StringBuilder("{\\fonttbl")
        tables.fonts.forEach { (name, id) ->
            sb.append("{\\f").append(id)
            sb.append(if (id == 0) "\\froman" else "\\fswiss")
            sb.append("\\fcharset0 ")
            sb.append(RtfEscaping.escapeRtf(name))
            sb.append(";}")
        }
        sb.append('}')
        return sb.toString()
    }

    fun colorTable(tables: RtfTables.Tables): String {
        if (tables.colors.isEmpty()) return "{\\colortbl;}"
        val sb = StringBuilder("{\\colortbl;")
        tables.colors.forEach { hex ->
            val rgb = hex.removePrefix("#").toIntOrNull(16) ?: 0
            sb.append("\\red").append((rgb shr 16) and 0xFF)
            sb.append("\\green").append((rgb shr 8) and 0xFF)
            sb.append("\\blue").append(rgb and 0xFF)
            sb.append(';')
        }
        sb.append('}')
        return sb.toString()
    }

    fun stylesheetTable(document: ParsedDocument): String {
        val paragraphStyles = document.styles.paragraphStyles
        val textStyles = document.styles.textStyles
        if (paragraphStyles.isEmpty() && textStyles.isEmpty()) return ""

        val sb = StringBuilder("{\\stylesheet")
        var idx = 0
        paragraphStyles.forEach { (id, style) ->
            idx++
            sb.append("{\\s").append(idx)
            val name = style.styleName ?: id
            sb.append(' ').append(RtfEscaping.escapeRtf(name)).append(";}")
        }
        textStyles.forEach { (id, style) ->
            idx++
            sb.append("{\\*\\cs").append(idx)
            val name = style.characterStyleName ?: id
            sb.append(' ').append(RtfEscaping.escapeRtf(name)).append(";}")
        }
        sb.append('}')
        return sb.toString()
    }

    fun infoGroup(document: ParsedDocument): String {
        val meta = document.metadata
        val fields = linkedMapOf<String, String>()
        meta.title?.let { fields["title"] = it }
        meta.subject?.let { fields["subject"] = it }
        meta.creator?.let { fields["author"] = it }
        meta.description?.let { fields["comment"] = it }
        if (meta.keywords.isNotEmpty()) fields["keywords"] = meta.keywords.joinToString(";")
        if (fields.isEmpty()) return ""
        val sb = StringBuilder("{\\info")
        fields.forEach { (key, value) ->
            sb.append("{\\").append(key).append(' ').append(RtfEscaping.escapeRtf(value)).append('}')
        }
        sb.append('}')
        return sb.toString()
    }
}
