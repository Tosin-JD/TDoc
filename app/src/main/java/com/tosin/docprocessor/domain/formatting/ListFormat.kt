package com.tosin.docprocessor.domain.formatting

/**
 * Pure value model for list creation and list formatting (WF-F6–F17).
 *
 * Nothing in this file knows about Android, XML or the editor UI. UI code
 * builds a [ListFormatPatch], `EditorViewModel` routes it through
 * `ListFormatPolicy`, and the result is applied with `applyMutation`.
 */

/** Kind of list attached to a paragraph. */
enum class ListFormatKind {
    NONE, BULLET, NUMBERED, LEGAL, CHECKBOX
}

/**
 * Numbering formats shared by OOXML `w:numFmt` and ODF `style:num-format`.
 * [storageName] is the OOXML value written by the DOCX serializer.
 */
enum class ListNumberFormat(val storageName: String) {
    DECIMAL("decimal"),
    DECIMAL_ZERO("decimalZero"),
    LOWER_LETTER("lowerLetter"),
    UPPER_LETTER("upperLetter"),
    LOWER_ROMAN("lowerRoman"),
    UPPER_ROMAN("upperRoman"),
    ORDINAL_TEXT("ordinalText"),
    BULLET("bullet"),
    NONE("none");

    val isOrdered: Boolean
        get() = this != BULLET && this != NONE

    companion object {
        /** Accepts OOXML names, ODF single-letter names and Kotlin enum names. */
        fun fromName(raw: String?): ListNumberFormat {
            val value = raw?.trim().orEmpty()
            if (value.isEmpty()) return DECIMAL
            return entries.firstOrNull { candidate ->
                candidate.storageName.equals(value, ignoreCase = true) ||
                    candidate.name.equals(value, ignoreCase = true)
            } ?: when (value) {
                "a" -> LOWER_LETTER
                "A" -> UPPER_LETTER
                "i" -> LOWER_ROMAN
                "I" -> UPPER_ROMAN
                "decimalzero", "decimal-zero" -> DECIMAL_ZERO
                "ordinal" -> ORDINAL_TEXT
                else -> DECIMAL
            }
        }
    }
}

/**
 * Definition of one list level. `levelText` uses `%n` placeholders where `n`
 * is the 1-based level number, e.g. `%1.`, `%1.%2.` for legal numbering.
 */
data class ListLevelTemplate(
    val level: Int,
    val format: ListNumberFormat = ListNumberFormat.DECIMAL,
    val levelText: String? = null,
    val bulletChar: String? = null,
    val bulletFont: String? = null,
    val bulletSizePoints: Float? = null,
    val start: Int = 1,
    val indentPoints: Float? = null,
    val suffix: String = "."
)

/** A reusable multilevel list definition (WF-F9). */
data class ListTemplate(
    val id: String,
    val name: String,
    val levels: List<ListLevelTemplate> = emptyList(),
    val isLegal: Boolean = false
) {
    /** Level definition for [index], falling back to a safe numbered level. */
    fun level(index: Int): ListLevelTemplate {
        val safe = index.coerceIn(0, MAX_LEVELS - 1)
        return levels.firstOrNull { it.level == safe }
            ?: if (isLegal) {
                ListLevelTemplate(
                    level = safe,
                    levelText = (1..(safe + 1)).joinToString(".") { "%$it" } + "."
                )
            } else {
                ListLevelTemplate(level = safe)
            }
    }

    companion object {
        const val MAX_LEVELS = 9

        val BULLETS = ListTemplate(
            id = "builtin:bullets",
            name = "Bullets",
            levels = List(MAX_LEVELS) { level ->
                ListLevelTemplate(
                    level = level,
                    format = ListNumberFormat.BULLET,
                    bulletChar = when (level % 3) {
                        0 -> "•"
                        1 -> "◦"
                        else -> "▪"
                    },
                    levelText = when (level % 3) {
                        0 -> "•"
                        1 -> "◦"
                        else -> "▪"
                    },
                    indentPoints = 36f * (level + 1)
                )
            }
        )

        val NUMBERS = ListTemplate(
            id = "builtin:numbers",
            name = "Numbers",
            levels = List(MAX_LEVELS) { level ->
                ListLevelTemplate(
                    level = level,
                    format = ListNumberFormat.DECIMAL,
                    levelText = "%${level + 1}.",
                    indentPoints = 36f * (level + 1)
                )
            }
        )

        val LEGAL = ListTemplate(
            id = "builtin:legal",
            name = "Legal",
            isLegal = true,
            levels = List(MAX_LEVELS) { level ->
                ListLevelTemplate(
                    level = level,
                    format = ListNumberFormat.DECIMAL,
                    levelText = (1..(level + 1)).joinToString(".") { "%$it" } + ".",
                    indentPoints = 36f * (level + 1)
                )
            }
        )

        val CHECKBOXES = ListTemplate(
            id = "builtin:checkboxes",
            name = "Checkboxes",
            levels = List(MAX_LEVELS) { level ->
                ListLevelTemplate(
                    level = level,
                    format = ListNumberFormat.BULLET,
                    bulletChar = "☐",
                    levelText = "☐",
                    indentPoints = 36f * (level + 1)
                )
            }
        )

        fun builtIn(id: String?): ListTemplate? = when (id) {
            BULLETS.id -> BULLETS
            NUMBERS.id -> NUMBERS
            LEGAL.id -> LEGAL
            CHECKBOXES.id -> CHECKBOXES
            else -> null
        }
    }
}

/**
 * Immutable patch describing a list operation. All fields are optional:
 * `null` means "leave unchanged", so the same patch type serves create,
 * reformat, restart, continue, indent and remove operations.
 */
data class ListFormatPatch(
    val kind: ListFormatKind? = null,
    val numberFormat: ListNumberFormat? = null,
    val bulletChar: String? = null,
    val bulletFont: String? = null,
    val bulletSizePoints: Float? = null,
    val level: Int? = null,
    /** Relative level change; used by promote/demote. Ignored when [level] is set. */
    val levelDelta: Int? = null,
    val startValue: Int? = null,
    val restart: Boolean? = null,
    val continueFromListId: String? = null,
    val template: ListTemplate? = null,
    val checked: Boolean? = null,
    val indentPoints: Float? = null,
    /** Relative indent change in points; used by indent controls. */
    val indentDeltaPoints: Float? = null,
    val isLegal: Boolean? = null,
    /** List identity to assign; generated automatically by the policy when absent. */
    val listId: String? = null
) {
    val isEmpty: Boolean
        get() = kind == null && numberFormat == null && bulletChar == null &&
            bulletFont == null && bulletSizePoints == null && level == null &&
            levelDelta == null && startValue == null && restart == null &&
            continueFromListId == null && template == null && checked == null &&
            indentPoints == null && indentDeltaPoints == null && isLegal == null &&
            listId == null

    companion object {
        val EMPTY = ListFormatPatch()

        fun bullet(char: String? = null, font: String? = null): ListFormatPatch =
            ListFormatPatch(kind = ListFormatKind.BULLET, bulletChar = char, bulletFont = font)

        fun numbered(format: ListNumberFormat = ListNumberFormat.DECIMAL): ListFormatPatch =
            ListFormatPatch(kind = ListFormatKind.NUMBERED, numberFormat = format)

        fun checkbox(checked: Boolean = false): ListFormatPatch =
            ListFormatPatch(kind = ListFormatKind.CHECKBOX, checked = checked)

        fun remove(): ListFormatPatch = ListFormatPatch(kind = ListFormatKind.NONE)
    }
}
