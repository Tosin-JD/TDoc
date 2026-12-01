package com.tosin.docprocessor.domain.document.model.style

import com.tosin.docprocessor.domain.formatting.ListNumberFormat

enum class ListKind { ORDERED, UNORDERED, MIXED }

data class ListLevel(
    val level: Int,
    val format: String? = null,
    val levelText: String? = null,
    val start: Int? = null,
    val indentPoints: Double? = null,
    /** `w:lvl/w:pPr/w:ind@w:hanging` in points (WF-S1). */
    val indentHangingPoints: Double? = null,
    val bulletFont: String? = null,
    val bulletChar: String? = null,
    val isLegal: Boolean = false,
    /** Authored marker font size in points (OOXML `w:sz` is in half-points). */
    val bulletSizePoints: Double? = null,
    /** Text following the last `%n` placeholder (`"."`, `")"`, …). */
    val suffix: String? = null,
    /** `w:lvl/w:rPr` marker styling (WF-S2); null = inherit defaults. */
    val markerColor: String? = null,
    val markerBold: Boolean? = null,
    val markerItalic: Boolean? = null
)

data class ListStyle(
    val styleId: String? = null,
    val styleName: String? = null,
    val levels: Map<Int, ListLevel> = emptyMap(),
    val kind: ListKind = ListKind.UNORDERED
)

/**
 * Pure, format-neutral helpers for deriving editor list metadata while importing.
 *
 * Kept beside the style model so both the DOCX and ODF importers can derive the
 * same built-in template ids, suffixes and legal level templates without an
 * Android dependency. Values produced here are only the *initial* projection;
 * [com.tosin.docprocessor.domain.editor.ListNumberingPolicy] re-renders labels.
 */
object ListNumberingTemplates {
    const val BULLETS = "builtin:bullets"
    const val NUMBERS = "builtin:numbers"
    const val LEGAL = "builtin:legal"
    const val CHECKBOXES = "builtin:checkboxes"

    private val PLACEHOLDER = Regex("%[1-9]")
    private val CHECKED_GLYPHS = setOf("☑", "☒", "\u2611", "\u2612")
    private val UNCHECKED_GLYPHS = setOf("☐", "□", "\u2610", "¨")

    /** Built-in template id for a level's format/legal/checkbox classification. */
    fun templateId(format: String?, isLegal: Boolean, isCheckbox: Boolean): String = when {
        isCheckbox -> CHECKBOXES
        isLegal -> LEGAL
        ListNumberFormat.fromName(format).isOrdered -> NUMBERS
        else -> BULLETS
    }

    fun isOrderedFormat(format: String?): Boolean = ListNumberFormat.fromName(format).isOrdered

    /** Marker suffix authored after the last placeholder; `"."` when unspecified. */
    fun suffix(levelText: String?, format: String? = null): String {
        val text = levelText?.trim().orEmpty()
        val last = PLACEHOLDER.findAll(text).toList().lastOrNull() ?: return "."
        return text.substring(last.range.last + 1).trim().ifEmpty { "." }
    }

    /** True when [levelText] already substitutes every placeholder of a legal level. */
    fun hasPlaceholders(levelText: String?, count: Int): Boolean {
        if (levelText == null || count <= 0) return false
        val present = PLACEHOLDER.findAll(levelText).map { it.value }.toSet()
        return (1..count).all { "%$it" in present }
    }

    /** Legal numbering uses at least two level placeholders (e.g. `%1.%2.`). */
    fun isLegalText(levelText: String?): Boolean =
        PLACEHOLDER.findAll(levelText.orEmpty()).count() >= 2

    /**
     * Normalises a legal level text so it contains every `%1..%n` placeholder.
     * Existing authored text is kept when complete; otherwise it is rebuilt with
     * the authored suffix (defaulting to `"."`).
     */
    fun legalLevelText(levelText: String?, level: Int): String {
        val count = (level + 1).coerceIn(1, 9)
        if (hasPlaceholders(levelText, count)) return levelText!!
        return (1..count).joinToString(".") { "%$it" } + suffix(levelText)
    }

    /** `(isCheckbox, isChecked)` for a checkbox glyph, or null for other markers. */
    fun checkboxState(glyph: String?): Pair<Boolean, Boolean>? = when (glyph?.trim()) {
        in CHECKED_GLYPHS -> true to true
        in UNCHECKED_GLYPHS -> true to false
        else -> null
    }
}
