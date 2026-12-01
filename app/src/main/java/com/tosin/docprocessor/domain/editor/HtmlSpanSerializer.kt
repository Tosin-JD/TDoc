package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Conservative [TextSpan] → HTML fragment serializer (WF-C14). Emits the
 * common inline formatting (bold/italic/underline/strike/super/sub, colour,
 * highlight, size, family, links); exotic properties degrade to plain text.
 * Pure JVM — unit-testable.
 */
object HtmlSpanSerializer {

    fun spansToHtml(spans: List<TextSpan>): String =
        spans.joinToString("") { spanToHtml(it) }

    fun spanToHtml(span: TextSpan): String {
        var html = escape(span.text)
        if (html.isEmpty()) return html

        if (span.isSuperscript) html = "<sup>$html</sup>"
        if (span.isSubscript && !span.isSuperscript) html = "<sub>$html</sub>"
        if (span.isBold) html = "<b>$html</b>"
        if (span.isItalic) html = "<i>$html</i>"
        if (span.isUnderline) html = "<u>$html</u>"
        if (span.isStrikethrough) html = "<s>$html</s>"

        val styles = mutableListOf<String>()
        cssColor(span.color)?.let { styles += "color:$it" }
        // Highlight wins over run shading for the background (WF-D11).
        (cssColor(span.highlightColor) ?: cssColor(
            com.tosin.docprocessor.domain.formatting.CharacterShadingPolicy.renderFill(span.shading)
        ))?.let { styles += "background-color:$it" }
        span.fontSize?.takeIf { it > 0f }?.let { styles += "font-size:${it}pt" }
        span.fontFamily?.takeIf { it.isNotBlank() }?.let {
            styles += "font-family:'${escape(it)}'"
        }
        span.characterSpacing?.let { twips ->
            com.tosin.docprocessor.domain.typography.LetterSpacingPolicy.pointsFromTwips(twips)
                ?.let { styles += "letter-spacing:${it}pt" }
        }
        com.tosin.docprocessor.domain.formatting.CharacterUnderlinePolicy
            .toCssStyle(span.effectiveUnderlineKind())
            ?.let { styles += "text-decoration-style:$it" }
        cssColor(span.underlineColor)?.let { styles += "text-decoration-color:$it" }
        com.tosin.docprocessor.domain.formatting.CharacterCapsPolicy
            .toCss(span.isAllCaps, span.isSmallCaps).forEach { styles += it }
        span.language?.takeIf { it.isNotBlank() }?.let { styles += "lang:${escape(it)}" }
        if (styles.isNotEmpty()) {
            html = "<span style=\"${styles.joinToString(";")}\">$html</span>"
        }

        val href = span.hyperlink?.address?.takeIf { it.isNotBlank() }
        if (href != null) {
            val title = span.hyperlink.tooltip?.takeIf { it.isNotBlank() }
                ?.let { " title=\"${escape(it)}\"" } ?: ""
            html = "<a href=\"${escape(href)}\"$title>$html</a>"
        }
        return html
    }

    /** Wraps [innerHtml] in a block-level tag ([headingLevel] 0 → `<p>`). */
    fun blockToHtml(innerHtml: String, headingLevel: Int = 0): String {
        val tag = if (headingLevel in 1..6) "h$headingLevel" else "p"
        return "<$tag>$innerHtml</$tag>"
    }

    fun escape(text: String): String = buildString(text.length) {
        text.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    /**
     * Normalizes a document colour to a CSS colour value. Accepts `#RRGGBB`,
     * `RRGGBB`, `rgb()/rgba()` and common colour names; returns null for
     * anything else so exotic values degrade to inherited colour.
     */
    private fun cssColor(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            value.matches(Regex("#?[0-9A-Fa-f]{6}")) ->
                if (value.startsWith("#")) value else "#$value"

            value.matches(Regex("#[0-9A-Fa-f]{3}")) -> value
            value.matches(Regex("rgba?\\([^)]*\\)")) -> value
            value.matches(Regex("[a-zA-Z]+")) -> value.lowercase()
            else -> null
        }
    }
}
