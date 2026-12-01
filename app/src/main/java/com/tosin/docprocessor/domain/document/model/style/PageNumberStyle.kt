package com.tosin.docprocessor.domain.document.model.style

/** Authored page-number numeral format (WF-K10). */
enum class PageNumberFormat {
    DECIMAL, LOWER_ROMAN, UPPER_ROMAN, LOWER_LETTER, UPPER_LETTER;

    companion object {
        /** DOCX `w:pgNumType/@w:fmt` (`decimal`, `lowerRoman`, …). */
        fun fromDocxValue(value: String?): PageNumberFormat = when (value?.trim()?.lowercase()) {
            "lowerroman" -> LOWER_ROMAN
            "upperroman" -> UPPER_ROMAN
            "lowerletter" -> LOWER_LETTER
            "upperletter" -> UPPER_LETTER
            else -> DECIMAL
        }

        /** ODF `style:num-format` (`1`, `i`, `I`, `a`, `A`). */
        fun fromOdfValue(value: String?): PageNumberFormat = when (value?.trim()) {
            "i" -> LOWER_ROMAN
            "I" -> UPPER_ROMAN
            "a" -> LOWER_LETTER
            "A" -> UPPER_LETTER
            else -> DECIMAL
        }
    }

    val docxValue: String
        get() = when (this) {
            DECIMAL -> "decimal"
            LOWER_ROMAN -> "lowerRoman"
            UPPER_ROMAN -> "upperRoman"
            LOWER_LETTER -> "lowerLetter"
            UPPER_LETTER -> "upperLetter"
        }

    val odfValue: String
        get() = when (this) {
            DECIMAL -> "1"
            LOWER_ROMAN -> "i"
            UPPER_ROMAN -> "I"
            LOWER_LETTER -> "a"
            UPPER_LETTER -> "A"
        }
}

/** Horizontal placement of an authored page-number field (WF-K9). */
enum class PageNumberAlignment { LEFT, CENTER, RIGHT, INSIDE, OUTSIDE }

/** Which header/footer band hosts the page-number field (WF-K9). */
enum class PageNumberLocation { HEADER, FOOTER }

/**
 * Authored page-number placement (WF-K9): the band plus alignment. `INSIDE`/
 * `OUTSIDE` resolve against odd/even logical page numbers and document
 * direction via [com.tosin.docprocessor.domain.pagination.PageNumberPlacementPolicy].
 */
data class PageNumberPlacement(
    val location: PageNumberLocation = PageNumberLocation.FOOTER,
    val alignment: PageNumberAlignment = PageNumberAlignment.CENTER
)

/** Authored header/footer separator border (WF-K13); distinct from page borders. */
data class HeaderFooterBorder(
    val style: BorderLineStyle = BorderLineStyle.SINGLE,
    /** Border width in twips; 0 disables the separator. */
    val widthTwips: Int = 0,
    val color: String? = null,
    /** Extra padding between content and the separator, in twips. */
    val paddingTwips: Int = 0,
    val isEnabled: Boolean = true
)
