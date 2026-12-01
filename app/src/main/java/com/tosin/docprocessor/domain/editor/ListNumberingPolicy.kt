package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListLevelTemplate
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.model.DocumentElement
import java.util.UUID

/**
 * Pure, immutable numbering resolution for editor list paragraphs (WF-F1–F5,
 * WF-F10–F13). It only rewrites `Paragraph.listLabel`; text spans, styles and
 * every other block are returned untouched.
 *
 * Counters are per list identity and per level. Appending an item at level L
 * increments L and resets all deeper levels. `startOverride`/`restart` reset a
 * counter, `continueFromListId` seeds it once from an earlier list, and legal
 * templates substitute *all* `%n` placeholders — unlike the parser-time
 * [com.tosin.docprocessor.data.parser.common.ListMarkerFormatter], which only
 * knows its own level.
 *
 * Continuation fragments of a paragraph split across pages carry `listInfo`
 * but a null `listLabel`; those are deliberately skipped so a logical item is
 * counted once.
 */
object ListNumberingPolicy {

    /** Maximum nesting depth (Word/ODF both support nine levels). */
    const val MAX_LEVELS = ListTemplate.MAX_LEVELS

    private class Counter {
        val counts = IntArray(MAX_LEVELS)
        val starts = IntArray(MAX_LEVELS) { 1 }
        /** Last displayed value of each level; used for legal `%n` substitution. */
        val values = IntArray(MAX_LEVELS) { 0 }
        /** Prevents a continuation from re-seeding on every subsequent item. */
        var seeded = false
    }

    /**
     * Recomputes every list label in [elements] and returns a new element list.
     * The input list is never modified (Clean Architecture: pure domain logic).
     */
    fun renderLabels(elements: List<DocumentElement>): List<DocumentElement> {
        val counters = mutableMapOf<String, Counter>()
        var implicitKey: String? = null

        return elements.map { element ->
            if (element !is DocumentElement.Paragraph) {
                implicitKey = null
                return@map element
            }
            val info = element.listInfo
            if (info == null) {
                implicitKey = null
                return@map element
            }
            // A null label marks a continuation fragment of a split item: keep
            // it unlabelled and do not advance the counter a second time.
            if (element.listLabel == null) return@map element

            val level = info.level.coerceIn(0, MAX_LEVELS - 1)
            val key = info.listId ?: run {
                if (implicitKey == null) implicitKey = "implicit:${element.id}"
                implicitKey!!
            }
            val counter = counters.getOrPut(key) { Counter() }
            info.continueFromListId?.let { sourceId ->
                if (sourceId != key) counters[sourceId]?.let { seed(counter, it) }
            }

            val template = ListTemplate.builtIn(info.templateId)?.level(level)
            val value = advance(counter, info, level, template)

            val label = marker(info, template, value, counter.values, level) ?: return@map element
            element.copy(listLabel = label)
        }
    }

    /**
     * Renders the visible marker for one item.
     *
     * @param info the item's persisted list metadata
     * @param template optional level definition from a multilevel template
     * @param value 1-based value of this item's own level (start already applied)
     * @param currentValues last displayed value of each level; used for legal
     *        `%n` substitution
     * @param level zero-based nesting level
     */
    fun marker(
        info: ListInfo,
        template: ListLevelTemplate? = null,
        value: Int = info.startOverride ?: 1,
        currentValues: IntArray? = null,
        level: Int = info.level.coerceIn(0, MAX_LEVELS - 1)
    ): String? {
        if (info.isCheckbox) return if (info.isChecked) "☑" else "☐"

        val format = ListNumberFormat.fromName(info.format ?: template?.format?.storageName)
        if (format == ListNumberFormat.NONE) return null
        if (!format.isOrdered) {
            return if (info.isCheckbox) {
                if (info.isChecked) "☑" else "☐"
            } else {
                info.levelText?.takeIf { it.length <= 2 }
                    ?: template?.bulletChar
                    ?: "•"
            }
        }

        val legalText = if (info.isLegal) {
            (1..(level + 1)).joinToString(".") { "%$it" } + info.suffix
        } else {
            null
        }
        val rawTemplate = when {
            template?.levelText != null -> template.levelText
            info.isLegal -> legalText
            else -> info.levelText ?: "%${level + 1}${info.suffix}"
        }
        val levelValues = currentValues ?: IntArray(MAX_LEVELS) { 1 }.also { it[level] = value }
        var out = rawTemplate ?: "%${level + 1}${info.suffix}"
        var substituted = false
        for (index in (0..level)) {
            val placeholder = "%${index + 1}"
            if (out.contains(placeholder)) {
                val levelValue = if (index == level) value else levelValues[index].coerceAtLeast(1)
                out = out.replace(placeholder, formatNumber(levelValue, format))
                substituted = true
            }
        }
        if (!substituted) out += formatNumber(value, format)
        return out.trim().ifEmpty { null }
    }

    /** Numbers/letters/roman body used by [marker]. */
    fun formatNumber(value: Int, format: ListNumberFormat): String {
        val n = value.coerceAtLeast(0)
        return when (format) {
            ListNumberFormat.DECIMAL -> n.toString()
            ListNumberFormat.DECIMAL_ZERO -> n.toString().padStart(2, '0')
            ListNumberFormat.LOWER_LETTER -> letters(n, lowercase = true)
            ListNumberFormat.UPPER_LETTER -> letters(n, lowercase = false)
            ListNumberFormat.LOWER_ROMAN -> roman(n).lowercase()
            ListNumberFormat.UPPER_ROMAN -> roman(n)
            ListNumberFormat.ORDINAL_TEXT -> ordinalWords(n)
            ListNumberFormat.BULLET, ListNumberFormat.NONE -> n.toString()
        }
    }

    /** Last displayed value of list [listId] at [level], used to continue numbering. */
    fun lastValue(elements: List<DocumentElement>, listId: String, level: Int): Int? {
        val counter = counters(elements)[listId] ?: return null
        val safe = level.coerceIn(0, MAX_LEVELS - 1)
        return if (counter.counts[safe] > 0) counter.values[safe] else counter.starts[safe] - 1
    }

    /** Generates an identity that does not collide with existing list ids. */
    fun nextListId(existing: Collection<String>): String {
        var id = UUID.randomUUID().toString()
        while (id in existing) id = UUID.randomUUID().toString()
        return id
    }

    /** Kind implied by persisted list metadata (used by the UI state policy). */
    fun kindOf(info: ListInfo): ListFormatKind = when {
        info.isCheckbox -> ListFormatKind.CHECKBOX
        info.isLegal -> ListFormatKind.LEGAL
        ListNumberFormat.fromName(info.format).isOrdered -> ListFormatKind.NUMBERED
        else -> ListFormatKind.BULLET
    }

    /** Counter pass shared by [renderLabels] and [lastValue]. */
    private fun counters(elements: List<DocumentElement>): Map<String, Counter> {
        val result = mutableMapOf<String, Counter>()
        var implicitKey: String? = null
        elements.forEach { element ->
            if (element is DocumentElement.Paragraph &&
                element.listInfo != null && element.listLabel != null
            ) {
                val info = element.listInfo!!
                val level = info.level.coerceIn(0, MAX_LEVELS - 1)
                val key = info.listId ?: run {
                    if (implicitKey == null) implicitKey = "implicit:${element.id}"
                    implicitKey!!
                }
                val counter = result.getOrPut(key) { Counter() }
                info.continueFromListId?.let { source ->
                    if (source != key) result[source]?.let { seed(counter, it) }
                }
                advance(counter, info, level, ListTemplate.builtIn(info.templateId)?.level(level))
            } else {
                implicitKey = null
            }
        }
        return result
    }

    /** Copies the terminal state of a previous list into a continuation list once. */
    private fun seed(target: Counter, source: Counter) {
        if (target.seeded) return
        source.counts.copyInto(target.counts)
        source.starts.copyInto(target.starts)
        source.values.copyInto(target.values)
        target.seeded = true
    }

    /** Advances [counter] for one logical item and returns its displayed value. */
    private fun advance(
        counter: Counter,
        info: ListInfo,
        level: Int,
        template: ListLevelTemplate?
    ): Int {
        val start = info.startOverride ?: template?.start ?: 1
        if (info.restart || (counter.counts[level] == 0 && !counter.seeded)) {
            counter.starts[level] = start
            counter.counts[level] = 0
            counter.values[level] = start - 1
        }
        val value = counter.values[level] + 1
        counter.values[level] = value
        counter.counts[level] += 1
        for (deeper in (level + 1) until MAX_LEVELS) {
            counter.counts[deeper] = 0
            counter.values[deeper] = counter.starts[deeper] - 1
        }
        return value
    }

    private fun letters(value: Int, lowercase: Boolean): String {
        var n = value
        if (n <= 0) return if (lowercase) "a" else "A"
        val base = if (lowercase) 'a' else 'A'
        val builder = StringBuilder()
        while (n > 0) {
            n--
            builder.append((base.code + n % 26).toChar())
            n /= 26
        }
        return builder.reverse().toString()
    }



    private val ROMAN_VALUES = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC",
        50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
    )

    private val ORDINAL_ONES = listOf(
        "", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth",
        "tenth", "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth",
        "seventeenth", "eighteenth", "nineteenth"
    )
    private val ORDINAL_TENS = listOf(
        "", "", "twentieth", "thirtieth", "fortieth", "fiftieth", "sixtieth", "seventieth",
        "eightieth", "ninetieth"
    )
    private val CARDINAL_TENS = listOf(
        "", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"
    )

    private fun roman(value: Int): String {
        var n = value
        if (n <= 0) return ""
        val builder = StringBuilder()
        for ((amount, symbol) in ROMAN_VALUES) {
            while (n >= amount) {
                builder.append(symbol)
                n -= amount
            }
        }
        return builder.toString()
    }

    private fun ordinalWords(value: Int): String {
        val n = value.coerceAtLeast(0)
        if (n == 0) return "zeroth"
        if (n < 20) return ORDINAL_ONES[n]
        if (n < 100) {
            val tens = n / 10
            val ones = n % 10
            return if (ones == 0) ORDINAL_TENS[tens] else "${CARDINAL_TENS[tens]}-${ORDINAL_ONES[ones]}"
        }
        val suffix = when {
            n % 100 in 11..13 -> "th"
            n % 10 == 1 -> "st"
            n % 10 == 2 -> "nd"
            n % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }
}
