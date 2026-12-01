package com.tosin.docprocessor.domain.formatting

/**
 * Detects complex-script text for `w:bCs`/`w:iCs`/`w:szCs` application (R-04).
 *
 * Word applies the complex-script run properties to characters in complex
 * scripts (Arabic, Hebrew, Indic, Thai, Myanmar, Khmer…). The flat span model
 * cannot split a run per script, so the cs variants win when the run text
 * contains complex-script code points; otherwise the Latin props apply.
 */
object ComplexScriptPolicy {

    fun isComplexScriptCodePoint(codePoint: Int): Boolean =
        BidiPolicy.isRtl(codePoint) || when (codePoint) {
            // Indic blocks (Devanagari…Malayalam, Sinhala, Thai, Lao).
            in 0x0900..0x0D7F,
                // Thai + Lao.
            in 0x0E00..0x0E7F,
                // Myanmar.
            in 0x1000..0x109F,
                // Khmer.
            in 0x1780..0x17FF -> true

            else -> false
        }

    /** True when [text] contains at least one complex-script code point. */
    fun containsComplexScript(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (isComplexScriptCodePoint(cp)) return true
            i += Character.charCount(cp)
        }
        return false
    }
}
