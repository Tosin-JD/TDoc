package com.tosin.docprocessor.domain.document.model

/**
 * A field occurrence inside a header/footer story (WF-K3/K8). [startOffset]
 * and [endOffset] are UTF-16 offsets into the story's flattened plain text;
 * [cachedText] is the parse-time display value shown when no live
 * [com.tosin.docprocessor.domain.document.FieldContext] is available.
 */
data class HeaderFooterFieldOccurrence(
    val kind: HeaderFooterFieldKind,
    val instruction: String,
    val startOffset: Int,
    val endOffset: Int,
    val cachedText: String,
    val isSimple: Boolean = false
)

/** Tolerant field-kind classification for header/footer occurrences (WF-K3). */
enum class HeaderFooterFieldKind {
    PAGE, NUMPAGES, SECTION, SECTIONPAGES, STYLEREF, DATE, TIME, OTHER;

    companion object {
        fun fromString(value: String?): HeaderFooterFieldKind = when (value?.trim()?.uppercase()) {
            "PAGE" -> PAGE
            "NUMPAGES" -> NUMPAGES
            "SECTION" -> SECTION
            "SECTIONPAGES" -> SECTIONPAGES
            "STYLEREF" -> STYLEREF
            "DATE" -> DATE
            "TIME" -> TIME
            else -> OTHER
        }
    }
}
