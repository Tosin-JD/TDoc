package com.tosin.docprocessor.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate

/** Section heading with the extra trailing padding used by the list dialog. */
@Composable
internal fun ListSectionLabel(text: String) {
    SectionLabel(text, endPadding = 16.dp)
}

/** Numbering formats cycled by the custom multilevel editor. */
internal val CUSTOM_FORMATS = listOf(
    ListNumberFormat.DECIMAL,
    ListNumberFormat.LOWER_LETTER,
    ListNumberFormat.UPPER_LETTER,
    ListNumberFormat.LOWER_ROMAN,
    ListNumberFormat.UPPER_ROMAN,
    ListNumberFormat.ORDINAL_TEXT,
    ListNumberFormat.DECIMAL_ZERO,
    ListNumberFormat.BULLET
)

/** Default numbering format for every custom list level. */
internal fun defaultCustomFormats(): Array<ListNumberFormat> =
    Array(ListTemplate.MAX_LEVELS) { ListNumberFormat.DECIMAL }

/** Default "%1.%2." style level text for every custom level. */
internal fun defaultCustomLevelTexts(): Array<String> =
    Array(ListTemplate.MAX_LEVELS) { level ->
        (1..(level + 1)).joinToString(".") { "%$it" } + "."
    }

/** Short user-facing label for a numbering format. */
internal fun formatLabel(format: ListNumberFormat): String = when (format) {
    ListNumberFormat.DECIMAL -> "1."
    ListNumberFormat.DECIMAL_ZERO -> "01."
    ListNumberFormat.LOWER_LETTER -> "a."
    ListNumberFormat.UPPER_LETTER -> "A."
    ListNumberFormat.LOWER_ROMAN -> "i."
    ListNumberFormat.UPPER_ROMAN -> "I."
    ListNumberFormat.ORDINAL_TEXT -> "1st"
    ListNumberFormat.BULLET -> "Bullet"
    ListNumberFormat.NONE -> "None"
}

/** Advances to the next format in [CUSTOM_FORMATS], wrapping at the end. */
internal fun nextCustomFormat(current: ListNumberFormat): ListNumberFormat {
    val index = CUSTOM_FORMATS.indexOf(current)
    return CUSTOM_FORMATS[(index + 1) % CUSTOM_FORMATS.size]
}
