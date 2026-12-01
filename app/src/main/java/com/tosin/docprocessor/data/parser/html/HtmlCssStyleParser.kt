package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind

/**
 * Parses the small inline-CSS subset emitted by HTML writers into [TextStyle].
 * This is a cascade-lite mapper, not a CSS engine.
 */
internal class HtmlCssStyleParser {

    /**
     * Applies `style="..."` declarations to [style], returning the updated style
     * and effective font size. Unknown declarations are ignored.
     */
    fun parseInlineStyle(
        css: String,
        style: TextStyle,
        sizePt: Double?
    ): Pair<TextStyle, Double?> {
        var s = style
        var sz = sizePt
        css.split(';').forEach { declaration ->
            val idx = declaration.indexOf(':')
            if (idx <= 0) return@forEach
            val property = declaration.substring(0, idx).trim().lowercase()
            val value = declaration.substring(idx + 1).trim()
            if (value.isEmpty()) return@forEach
            when (property) {
                "color" -> HtmlInlineMapper.normalizeColor(value)?.let { s = s.copy(color = it) }
                "background-color", "background" ->
                    HtmlInlineMapper.normalizeColor(value)?.let { s = s.copy(shading = Shading(fill = it)) }
                "font-size" -> parseCssFontSize(value, sz)?.let {
                    sz = it
                    s = s.copy(fontSizePoints = it)
                }
                "font-weight" -> {
                    val v = value.lowercase()
                    if (v == "bold" || v == "bolder" || v.toIntOrNull()?.let { it >= 600 } == true) {
                        s = s.copy(bold = true)
                    }
                }
                "font-style" -> {
                    val v = value.lowercase()
                    if (v == "italic" || v == "oblique") s = s.copy(italic = true)
                }
                "text-decoration", "text-decoration-line" -> {
                    val v = value.lowercase()
                    if (v.contains("underline")) s = s.copy(underline = UnderlineKind.SINGLE)
                    if (v.contains("line-through")) s = s.copy(strike = true)
                }
                "font-family" -> {
                    val family = value.split(',').firstOrNull()
                        ?.trim()?.trim('"', '\'')?.takeIf { it.isNotEmpty() }
                    if (family != null) s = s.copy(fontAscii = family, fontHAnsi = family)
                }
                else -> Unit
            }
        }
        return s to sz
    }

    /** Parses `12pt`, `16px`, `120%`, `1.2em`, or a unitless point size. */
    private fun parseCssFontSize(value: String, parentPt: Double?): Double? {
        val v = value.trim().lowercase()
        val number = v.takeWhile { it.isDigit() || it == '.' }.toDoubleOrNull() ?: return null
        return when {
            v.endsWith("pt") -> number
            v.endsWith("px") -> number * 0.75
            v.endsWith("%") -> (parentPt ?: HtmlInlineMapper.DEFAULT_FONT_SIZE_PT) * number / 100.0
            v.endsWith("em") || v.endsWith("rem") ->
                (parentPt ?: HtmlInlineMapper.DEFAULT_FONT_SIZE_PT) * number
            else -> number
        }
    }
}
