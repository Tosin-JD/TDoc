package com.tosin.docprocessor.domain.formatting

import java.util.Locale

/**
 * Change-case transforms (WF-D29).
 *
 * Pure text transforms applied to the *model* text (unlike caps formatting,
 * which is visual-only). All transforms are locale-aware and operate per
 * code point; callers split spans at selection boundaries so formatting and
 * non-text metadata are preserved.
 */
object CaseTransformPolicy {

    /** Applies [transform] to the text inside [start, end), preserving span formatting. */
    fun applyToSpans(
        spans: List<com.tosin.docprocessor.data.parser.internal.models.TextSpan>,
        start: Int,
        end: Int,
        transform: CaseTransform,
        locale: Locale = Locale.ROOT
    ): List<com.tosin.docprocessor.data.parser.internal.models.TextSpan> {
        val policy = com.tosin.docprocessor.domain.editor.TextSpanPolicy
        val from = start.coerceIn(0, policy.length(spans))
        val to = end.coerceIn(from, policy.length(spans))
        if (from == to) return spans
        val result = mutableListOf<com.tosin.docprocessor.data.parser.internal.models.TextSpan>()
        var offset = 0
        spans.forEach { span ->
            val spanStart = offset
            val spanEnd = offset + span.text.length
            offset = spanEnd
            if (spanEnd <= from || spanStart >= to || span.text.isEmpty()) {
                result += span
                return@forEach
            }
            val keepStart = (from - spanStart).coerceIn(0, span.text.length)
            val keepEnd = (to - spanStart).coerceIn(0, span.text.length)
            if (keepStart > 0) result += span.copy(text = span.text.substring(0, keepStart))
            if (keepEnd > keepStart) {
                result += span.copy(
                    text = transform(
                        span.text.substring(keepStart, keepEnd), transform, locale
                    )
                )
            }
            if (keepEnd < span.text.length) result += span.copy(text = span.text.substring(keepEnd))
        }
        return policy.concat(result)
    }

    enum class CaseTransform { UPPERCASE, LOWERCASE, TITLE_CASE, SENTENCE_CASE, TOGGLE_CASE }

    fun transform(text: String, transform: CaseTransform, locale: Locale = Locale.ROOT): String =
        when (transform) {
            CaseTransform.UPPERCASE -> text.uppercase(locale)
            CaseTransform.LOWERCASE -> text.lowercase(locale)
            CaseTransform.TOGGLE_CASE -> toggle(text, locale)
            CaseTransform.TITLE_CASE -> titleCase(text, locale)
            CaseTransform.SENTENCE_CASE -> sentenceCase(text, locale)
        }

    /** Per-character case flip; length preserving. */
    private fun toggle(text: String, locale: Locale): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ch = String(Character.toChars(cp))
            val flipped = when {
                ch.any { it.isUpperCase() } -> ch.lowercase(locale)
                else -> ch.uppercase(locale)
            }
            append(flipped)
            i += Character.charCount(cp)
        }
    }

    /**
     * Title case: first cased letter of each word uppercase, remaining cased
     * letters lowercase. "Word" boundaries follow whitespace and common
     * punctuation (hyphens/apostrophes keep the word going, matching Word's
     * behaviour for `McDonald`-style names is NOT attempted — deterministic
     * simplicity wins).
     */
    private fun titleCase(text: String, locale: Locale): String {
        val lowered = text.lowercase(locale)
        val out = StringBuilder(lowered.length)
        var wordStart = true
        var i = 0
        while (i < lowered.length) {
            val cp = lowered.codePointAt(i)
            val ch = String(Character.toChars(cp))
            when {
                Character.isLetter(cp) -> {
                    out.append(if (wordStart) ch.uppercase(locale) else ch)
                    wordStart = false
                }

                Character.isDigit(cp) -> {
                    out.append(ch)
                    wordStart = false
                }

                ch.any { it == '\'' || it == '’' } && out.isNotEmpty() -> {
                    // Apostrophe inside a word does not restart capitalization
                    // decisions for the following letter being lowercase already.
                    out.append(ch)
                }

                else -> {
                    out.append(ch)
                    wordStart = true
                }
            }
            i += Character.charCount(cp)
        }
        return out.toString()
    }

    /**
     * Sentence case: lowercase everything, then uppercase the first cased
     * letter after a sentence terminator (. ! ? followed by space/end) or at
     * the start.
     */
    private fun sentenceCase(text: String, locale: Locale): String {
        val lowered = text.lowercase(locale)
        val out = StringBuilder(lowered.length)
        var sentenceStart = true
        var i = 0
        while (i < lowered.length) {
            val cp = lowered.codePointAt(i)
            val ch = String(Character.toChars(cp))
            if (Character.isLetter(cp)) {
                out.append(if (sentenceStart) ch.uppercase(locale) else ch)
                sentenceStart = false
            } else {
                out.append(ch)
                if (cp == '.'.code || cp == '!'.code || cp == '?'.code || cp == '…'.code) {
                    // Peek: only treat as sentence end when followed by
                    // whitespace/end (handles "e.g." and decimals).
                    val nextIndex = i + Character.charCount(cp)
                    val next = if (nextIndex < lowered.length) lowered.codePointAt(nextIndex) else null
                    if (next == null || Character.isWhitespace(next)) sentenceStart = true
                }
            }
            i += Character.charCount(cp)
        }
        return out.toString()
    }
}
