package com.tosin.docprocessor.domain.typography

/**
 * Unicode script classification for font fallback (WF-D33).
 *
 * Classifies a single code point into the script bucket used to pick an
 * ordered font fallback chain. Pure JVM — no Android types.
 */
object ScriptClassifier {

    enum class Script {
        LATIN, CYRILLIC, GREEK, CJK, HIRAGANA_KATAKANA, HANGUL,
        ARABIC, HEBREW, DEVANAGARI, THAI, EMOJI, SYMBOL, OTHER
    }

    fun scriptOf(codePoint: Int): Script = when (codePoint) {
        in 0x4E00..0x9FFF, in 0x3400..0x4DBF, in 0x20000..0x2A6DF,
        in 0xF900..0xFAFF, in 0x3005..0x3007 -> Script.CJK

        in 0x3040..0x309F, in 0x30A0..0x30FF, in 0x31F0..0x31FF ->
            Script.HIRAGANA_KATAKANA

        in 0xAC00..0xD7AF, in 0x1100..0x11FF, in 0x3130..0x318F -> Script.HANGUL
        in 0x0590..0x05FF -> Script.HEBREW
        in 0x0600..0x06FF, in 0x0750..0x077F, in 0x08A0..0x08FF,
        in 0xFB50..0xFDFF, in 0xFE70..0xFEFF -> Script.ARABIC

        in 0x0900..0x097F -> Script.DEVANAGARI
        in 0x0E00..0x0E7F -> Script.THAI
        in 0x1F000..0x1FAFF, in 0x2600..0x27BF -> Script.EMOJI
        else -> when {
            codePoint in 0x0400..0x04FF -> Script.CYRILLIC
            codePoint in 0x0370..0x03FF -> Script.GREEK
            Character.isLetter(codePoint) -> Script.LATIN
            Character.getType(codePoint).let {
                it == Character.MATH_SYMBOL.toInt() ||
                        it == Character.CURRENCY_SYMBOL.toInt() ||
                        it == Character.MODIFIER_SYMBOL.toInt() ||
                        it == Character.OTHER_SYMBOL.toInt()
            } -> Script.SYMBOL

            else -> Script.OTHER
        }
    }

    /** Dominant script of [text] (first strongly-scripted char wins). */
    fun dominantScript(text: String): Script {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val s = scriptOf(cp)
            if (s != Script.OTHER && s != Script.SYMBOL) return s
            i += Character.charCount(cp)
        }
        return Script.LATIN
    }
}
