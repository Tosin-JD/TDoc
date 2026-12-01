package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.formatting.ListNumberFormat

internal object DocxXmlSupport {
    const val ListTemplateLevels = 9
    val DEFAULT_BULLETS = listOf("•", "◦", "▪")

    fun attr(value: String): String = XmlTextSanitizer.escapeAttribute(value)

    fun twips(points: Double) = (points * 20).toInt().coerceAtLeast(1)

    fun suffixValue(suffix: String): String = when {
        suffix.isBlank() -> "nothing"
        suffix.any { it.isWhitespace() } -> "space"
        else -> "tab"
    }

    fun normalizedFormat(marker: ListMarker): String =
        if (marker.isCheckbox) {
            ListNumberFormat.BULLET.storageName
        } else {
            // fromName also recognises ORDINAL_TEXT("ordinalText"), whose
            // storageName is preserved verbatim in w:numFmt.
            ListNumberFormat.fromName(marker.format).storageName
        }

    fun checkboxGlyph(marker: ListMarker): String = if (marker.isChecked) "☑" else "☐"
}
