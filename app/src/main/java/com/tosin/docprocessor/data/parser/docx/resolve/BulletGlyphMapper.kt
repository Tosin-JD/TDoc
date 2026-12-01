package com.tosin.docprocessor.data.parser.docx.resolve

/**
 * Normalizes OOXML bullet glyphs from legacy symbol fonts (Symbol, Wingdings, Webdings,
 * Courier New) and Private Use Area (PUA) codepoints into standard Unicode characters
 * that render cleanly with Android system fonts.
 */
internal object BulletGlyphMapper {

    private val SYMBOL_PUA_MAP = mapOf(
        "\uF0B7" to "•",
        "\u00B7" to "•",
        "\uF0A7" to "▪",
        "\uF06E" to "▪",
        "\uF076" to "❖",
        "\uF0D8" to "➢",
        "\uF0FC" to "✓",
        "\uF0FB" to "✗",
        "\uF0E0" to "⇒",
        "\uF0AE" to "→",
        "\uF071" to "❏",
        "\uF0A8" to "♦",
        "\uF0B0" to "°"
    )

    private val WINGDINGS_MAP = mapOf(
        "§" to "☑",
        "¨" to "☐",
        "\uF0A7" to "▪",
        "\uF06E" to "▪",
        "\uF076" to "❖",
        "\uF0D8" to "➢",
        "\uF0FC" to "✓",
        "\uF071" to "❏",
        "\uF0FE" to "☑",
        "\uF0A8" to "☐"
    )

    /**
     * Maps a raw `w:lvlText` glyph and optional `w:rFonts/@w:ascii` font name
     * to a Unicode bullet character.
     */
    fun normalize(text: String?, font: String?): String? {
        if (text == null) return null
        if (font?.contains("wingdings", ignoreCase = true) == true) {
            WINGDINGS_MAP[text]?.let { return it }
        }
        SYMBOL_PUA_MAP[text]?.let { return it }
        if (font?.contains("courier", ignoreCase = true) == true && text == "o") {
            return "◦"
        }
        // Fallback for any unmapped Private Use Area character (U+F000..U+F8FF)
        if (text.length == 1 && text[0].code in 0xF000..0xF8FF) {
            return "•"
        }
        return text
    }

    /**
     * Decodes `w:sym/@w:char`, a hexadecimal code point in the named symbol
     * font (ECMA-376), and maps known Wingdings/Symbol glyphs to Unicode.
     * Unmapped code points keep their decoded character; unparseable input is
     * returned unchanged so nothing is silently dropped.
     */
    fun decodeSymbol(rawChar: String?, font: String?): String? {
        if (rawChar == null) return null
        val trimmed = rawChar.trim()
        val code = trimmed.toIntOrNull(16) ?: return rawChar
        val decoded = runCatching { String(Character.toChars(code)) }.getOrNull() ?: return rawChar
        if (font?.contains("wingdings", ignoreCase = true) == true) {
            WINGDINGS_MAP[decoded]?.let { return it }
        }
        SYMBOL_PUA_MAP[decoded]?.let { return it }
        return decoded
    }
}
