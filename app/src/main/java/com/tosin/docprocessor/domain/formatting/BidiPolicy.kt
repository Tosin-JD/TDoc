package com.tosin.docprocessor.domain.formatting

/**
 * Bidirectional-text policy (WF-D18).
 *
 * Paragraph direction is a layout concern; run direction (`w:rtl`) is kept as
 * metadata on the span. This policy is pure/JVM so parsers, adapters and
 * renderers share one decision:
 *
 * - explicit direction (DOCX `w:bidi`, ODT `fo:direction`, HTML `dir`) wins;
 * - [TextDirection.AUTO] infers from the first strong directional character
 *   (Hebrew/Arabic blocks → RTL, everything else → LTR);
 * - unresolved → LTR.
 *
 * Selection/caret offsets always remain logical (UTF-16) indices; visual
 * reordering is delegated to the platform text stack (StaticLayout /
 * Compose), which never mutates the underlying string.
 */
object BidiPolicy {

    enum class TextDirection { LTR, RTL, AUTO }

    /**
     * Resolves the effective paragraph direction. [explicit] is the authored
     * value (may be null); [text] is the paragraph's plain text used for
     * AUTO inference.
     */
    fun resolve(explicit: TextDirection?, text: String): TextDirection = when (explicit) {
        TextDirection.LTR, TextDirection.RTL -> explicit
        TextDirection.AUTO, null -> infer(text)
    }

    /** First-strong heuristic: scans for the first strong LTR/RTL character. */
    fun infer(text: String): TextDirection {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            when {
                isRtl(cp) -> return TextDirection.RTL
                isLtr(cp) -> return TextDirection.LTR
            }
            i += Character.charCount(cp)
        }
        return TextDirection.LTR
    }

    /** True for code points in Hebrew, Arabic and related RTL blocks. */
    fun isRtl(codePoint: Int): Boolean = when (codePoint) {
        in 0x0590..0x05FF,   // Hebrew
        in 0x0600..0x06FF,   // Arabic
        in 0x0750..0x077F,   // Arabic Supplement
        in 0x08A0..0x08FF,   // Arabic Extended-A
        in 0xFB1D..0xFB4F,   // Hebrew presentation forms
        in 0xFB50..0xFDFF,   // Arabic presentation forms A
        in 0xFE70..0xFEFF,   // Arabic presentation forms B
        in 0x10800..0x10FFF, // Imperial Aramaic, Phoenician, etc.
        in 0x1E800..0x1EFFF -> true

        else -> false
    }

    /** True for strongly-left-to-right letters (Latin, Greek, Cyrillic, CJK…). */
    fun isLtr(codePoint: Int): Boolean {
        if (Character.isLetter(codePoint) || Character.getType(codePoint) == Character.OTHER_LETTER.toInt()) {
            return !isRtl(codePoint)
        }
        return false
    }

    /** Parses an authored direction token (`rtl`, `ltr`, `auto`, `rtlPara`…). */
    fun parse(token: String?): TextDirection? = when (token?.trim()?.lowercase()) {
        "rtl", "rtlPara".lowercase(), "rtlpara" -> TextDirection.RTL
        "ltr", "ltrPara".lowercase(), "ltrpara" -> TextDirection.LTR
        "auto" -> TextDirection.AUTO
        else -> null
    }

    /**
     * Maps a logical paragraph alignment onto the visual edge for [direction].
     * START/END follow the paragraph direction: in RTL, START renders at the
     * right edge. CENTER/JUSTIFIED/DISTRIBUTED are direction-neutral.
     */
    fun visualAlignment(
        alignment: com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment,
        direction: TextDirection
    ): com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment {
        if (direction != TextDirection.RTL) return alignment
        return when (alignment) {
            com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment.START ->
                com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment.END

            com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment.END ->
                com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment.START

            else -> alignment
        }
    }
}
