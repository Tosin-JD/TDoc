package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer

/** Pure XML string helpers shared by the ODT serializers. */
internal object OdtXmlSupport {
    fun text(value: String): String = XmlTextSanitizer.escapeText(value)
    fun attr(value: String): String = XmlTextSanitizer.escapeAttribute(value)
    fun decimal(value: Double): String = value.toString().removeSuffix(".0")

    /** Normalises a colour to `#RRGGBB` when it is a plain hex value. */
    fun odfColor(value: String?): String? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val hex = raw.removePrefix("#")
        return if (hex.length == 6 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            "#${hex.uppercase()}"
        } else {
            raw
        }
    }

    fun shadingColor(fill: String?): String? =
        fill?.takeUnless { it.equals("auto", true) }?.let(::odfColor)
}
