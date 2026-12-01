package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.style.PageNumberFormat

/**
 * Pure numeral formatter for authored page numbers (WF-K10). Decimal is the
 * identity; letters continue past `z` (`aa`, `ab`, …); Roman numerals use
 * standard additive/subtractive symbols and repeat `M` for values above 3999
 * so formatting is total and deterministic.
 */
object PageNumberFormatter {

    fun format(value: Int, format: PageNumberFormat): String = when (format) {
        PageNumberFormat.DECIMAL -> value.toString()
        PageNumberFormat.LOWER_LETTER -> letters(value, uppercase = false)
        PageNumberFormat.UPPER_LETTER -> letters(value, uppercase = true)
        PageNumberFormat.LOWER_ROMAN -> roman(value).lowercase()
        PageNumberFormat.UPPER_ROMAN -> roman(value)
    }

    /** Bijective base-26: 1→a, 26→z, 27→aa, 28→ab, … */
    private fun letters(value: Int, uppercase: Boolean): String {
        if (value <= 0) return value.toString()
        val sb = StringBuilder()
        var n = value
        while (n > 0) {
            n--
            sb.append('a' + (n % 26))
            n /= 26
        }
        val result = sb.reverse().toString()
        return if (uppercase) result.uppercase() else result
    }

    /** Additive/subtractive Roman numerals; >3999 repeats `M` (documented). */
    private fun roman(value: Int): String {
        if (value <= 0) return value.toString()
        val table = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
            100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
        )
        val sb = StringBuilder()
        var remaining = value
        table.forEach { (amount, symbol) ->
            while (remaining >= amount) {
                sb.append(symbol)
                remaining -= amount
            }
        }
        return sb.toString()
    }
}
