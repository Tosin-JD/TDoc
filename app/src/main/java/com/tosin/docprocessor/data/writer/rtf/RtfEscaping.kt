package com.tosin.docprocessor.data.writer.rtf

/** Pure RTF text/number escaping shared by every emitter. */
internal object RtfEscaping {
    fun twips(points: Double): Int = Math.round(points * 20).toInt()

    /** Map a "#RRGGBB" highlight back to the fixed `\highlightN` palette index. */
    fun highlightIndex(hex: String): Int? {
        val normalized = "#" + hex.trim().removePrefix("#").uppercase()
        val palette = listOf(
            "#000000", "#000000", "#0000FF", "#00FFFF", "#00FF00", "#FF00FF",
            "#FF0000", "#FFFF00", "#FFFFFF", "#00007F", "#007F7F", "#007F00",
            "#7F007F", "#7F0000", "#7F7F00", "#7F7F7F", "#C0C0C0"
        )
        val index = palette.indexOf(normalized)
        return index.takeIf { it >= 0 }
    }

    /** Escapes text for RTF: control chars, braces, backslash, non-ASCII → \uN?. */
    fun escapeRtf(text: String): String {
        val sb = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\\' -> sb.append("\\\\")
                c == '{' -> sb.append("\\{")
                c == '}' -> sb.append("\\}")
                c == '\n' -> sb.append("\\par ")
                c == '\r' -> Unit
                c == '\t' -> sb.append("\\tab ")
                c.code < 0x20 || c.code == 0x7F -> sb.append("\\u0?")
                c.code > 0x7E -> {
                    val cp = Character.codePointAt(text, i)
                    // \uN is a signed 16-bit value; supplementary characters are
                    // emitted as a surrogate pair, each \u escaped separately.
                    for (unit in Character.toChars(cp)) {
                        val signed = if (unit.code > 0x7FFF) unit.code - 0x10000 else unit.code
                        sb.append("\\u").append(signed).append('?')
                    }
                    i += Character.charCount(cp) - 1
                }

                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }
}
