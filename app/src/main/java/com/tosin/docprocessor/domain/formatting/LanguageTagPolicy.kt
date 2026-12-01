package com.tosin.docprocessor.domain.formatting

import java.util.Locale

/**
 * Language-tag policy (WF-D17).
 *
 * Document formats store BCP-47-ish tags (`w:lang w:val`, `fo:language`,
 * HTML `lang`). This policy normalizes and validates them into
 * [java.util.Locale] values for Compose `SpanStyle.locale` / Android
 * `LocaleSpan`. It is pure JVM — no Android types — so it is unit-testable.
 *
 * OOXML `w:lang` may carry several space-separated tags (val, eastAsia, bidi);
 * only the first is used for run-level locale selection.
 */
object LanguageTagPolicy {

    /**
     * Normalizes a raw document language tag to a BCP-47 tag, or null when
     * the input is blank/invalid. Accepts `en-US`, `en_US`, `EN`, and the
     * OOXML multi-value form (`en-US ar-SA`) by taking the first token.
     */
    fun normalize(tag: String?): String? {
        val first = tag?.trim()?.split(Regex("\\s+"))?.firstOrNull() ?: return null
        if (first.isEmpty()) return null
        val cleaned = first.replace('_', '-').trim()
        if (!BCP47ISH.matches(cleaned)) return null
        return cleaned
    }

    /** Converts a document tag to a [Locale]; null when invalid/unsupported. */
    fun toLocale(tag: String?): Locale? {
        val normalized = normalize(tag) ?: return null
        return runCatching { Locale.forLanguageTag(normalized) }
            .getOrNull()
            ?.takeIf { it.language.isNotEmpty() }
    }

    /** Inverse: [Locale] → BCP-47 tag for writers. */
    fun toTag(locale: Locale): String = locale.toLanguageTag()

    private val BCP47ISH = Regex("^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})*$")
}
