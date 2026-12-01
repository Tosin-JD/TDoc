package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import org.jsoup.nodes.Element

/** Parses the small paragraph-level presentation subset used by HTML writers. */
internal class HtmlParagraphStyleParser {

    /**
     * Paragraph-level presentation hints: the legacy `align` attribute and the
     * small subset of inline CSS the writer emits (`text-align`, margins,
     * `text-indent`). Other declarations are ignored.
     */
    fun parse(element: Element): ParagraphStyle {
        var style = ParagraphStyle()
        when (element.attr("align").trim().lowercase()) {
            "center" -> style = style.copy(alignment = TextAlignment.CENTER)
            "right" -> style = style.copy(alignment = TextAlignment.END)
            "justify" -> style = style.copy(alignment = TextAlignment.JUSTIFIED)
            else -> Unit
        }
        val css = element.attr("style")
        if (css.isBlank()) return style
        css.split(';').forEach { declaration ->
            val idx = declaration.indexOf(':')
            if (idx <= 0) return@forEach
            val property = declaration.substring(0, idx).trim().lowercase()
            val value = declaration.substring(idx + 1).trim()
            when (property) {
                "text-align" -> {
                    style = style.copy(
                        alignment = when (value.lowercase()) {
                            "center" -> TextAlignment.CENTER
                            "right", "end" -> TextAlignment.END
                            "justify" -> TextAlignment.JUSTIFIED
                            "left", "start" -> TextAlignment.START
                            else -> style.alignment
                        }
                    )
                }
                "margin-left" -> cssLengthPt(value)?.let {
                    style = style.copy(indentationStartPoints = it)
                }
                "margin-right" -> cssLengthPt(value)?.let {
                    style = style.copy(indentationEndPoints = it)
                }
                "margin-top" -> cssLengthPt(value)?.let {
                    style = style.copy(spaceBeforePoints = it)
                }
                "margin-bottom" -> cssLengthPt(value)?.let {
                    style = style.copy(spaceAfterPoints = it)
                }
                "text-indent" -> cssLengthPt(value)?.let {
                    if (it >= 0) style = style.copy(firstLineIndentPoints = it)
                    else style = style.copy(hangingIndentPoints = -it)
                }
                else -> Unit
            }
        }
        return style
    }

    /** Parses `24pt`, `32px`, or a unitless point value; null otherwise. */
    private fun cssLengthPt(value: String): Double? {
        val v = value.trim().lowercase()
        val number = v.takeWhile { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull()
            ?: return null
        return when {
            v.endsWith("pt") -> number
            v.endsWith("px") -> number * 0.75
            v.endsWith("%") || v.endsWith("em") || v.endsWith("rem") -> null
            else -> number
        }
    }
}
