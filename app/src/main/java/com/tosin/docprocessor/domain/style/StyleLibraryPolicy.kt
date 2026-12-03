package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * Read model and naming rules for the document style library (WF-E16/WF-D30).
 *
 * The gallery lists are shared by the paragraph/character format sheets so a
 * style created, renamed, updated or deleted from one surface is immediately
 * visible (and correctly protected) in the other. Mutations themselves stay in
 * the dedicated edit policies; this object only derives the catalogue view and
 * validates user input before a mutation is attempted.
 */
object StyleLibraryPolicy {

    enum class Kind { PARAGRAPH, CHARACTER }

    /** One catalogue entry as presented to the style manager. */
    data class Entry(
        val id: String,
        val name: String,
        val kind: Kind,
        val basedOn: String? = null,
        val uiPriority: Int = DEFAULT_PRIORITY,
        val isQuickStyle: Boolean = false,
        val preview: Preview = Preview()
    ) {
        /** Built-in styles can be restyled but never renamed away or deleted. */
        val isBuiltIn: Boolean get() = !StyleDeletionPolicy.isDeletable(id)
        val isDeletable: Boolean get() = StyleDeletionPolicy.isDeletable(id)
    }

    /** Typographic summary rendered beside a style name. */
    data class Preview(
        val fontSizePoints: Double? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val color: String? = null,
        val alignment: String? = null,
        val outlineLevel: Int? = null
    ) {
        /** Compact, human-readable sample ("16 pt · Bold · Centered"). */
        fun summary(): String = buildList {
            fontSizePoints?.let { add(formatPoints(it)) }
            if (bold) add("Bold")
            if (italic) add("Italic")
            when (alignment?.lowercase()) {
                "center" -> add("Centered")
                "end", "right" -> add("Right")
                "justified" -> add("Justified")
                "distributed" -> add("Distributed")
            }
            color?.let { add(formatColor(it)) }
        }.joinToString(" · ")
    }

    const val DEFAULT_PRIORITY: Int = 99

    /** Longest accepted style name; Word tolerates 255, we stay well under. */
    const val MAX_NAME_LENGTH: Int = 80

    fun entries(catalogue: StyleCatalogue, kind: Kind): List<Entry> = when (kind) {
        Kind.PARAGRAPH -> paragraphEntries(catalogue)
        Kind.CHARACTER -> characterEntries(catalogue)
    }

    /** Every paragraph style in the catalogue, ordered for the style manager. */
    fun paragraphEntries(catalogue: StyleCatalogue): List<Entry> =
        catalogue.paragraphStyles.map { (id, style) ->
            val resolvedId = style.styleId ?: id
            Entry(
                id = resolvedId,
                name = style.styleName ?: resolvedId,
                kind = Kind.PARAGRAPH,
                basedOn = style.basedOn,
                uiPriority = style.uiPriority ?: priorityFor(resolvedId, style.outlineLevel),
                isQuickStyle = style.qFormat == true,
                preview = paragraphPreview(style)
            )
        }.sortedWith(entryOrder()).distinctBy { it.id }

    /** Every character style in the catalogue, ordered for the style manager. */
    fun characterEntries(catalogue: StyleCatalogue): List<Entry> =
        catalogue.textStyles.map { (id, style) ->
            val resolvedId = style.characterStyleId ?: id
            Entry(
                id = resolvedId,
                name = style.characterStyleName ?: resolvedId,
                kind = Kind.CHARACTER,
                basedOn = style.basedOn,
                uiPriority = style.uiPriority ?: DEFAULT_PRIORITY,
                isQuickStyle = style.qFormat == true,
                preview = characterPreview(style)
            )
        }.sortedWith(entryOrder()).distinctBy { it.id }

    /** Gallery entries limited to the most useful styles, Normal first. */
    fun quickParagraphEntries(catalogue: StyleCatalogue, limit: Int = 40): List<Entry> =
        paragraphEntries(catalogue).take(limit)

    /** Gallery entries limited to the most useful character styles. */
    fun quickCharacterEntries(catalogue: StyleCatalogue, limit: Int = 12): List<Entry> =
        characterEntries(catalogue).take(limit)

    /**
     * Validates a new/renamed style name against the catalogue, returning a
     * user-facing error or null when the name is usable. [excludingId] lets a
     * rename keep its own name (matched case-insensitively).
     */
    fun validateName(
        catalogue: StyleCatalogue,
        kind: Kind,
        name: String,
        excludingId: String? = null
    ): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return if (kind == Kind.PARAGRAPH) "Style name cannot be empty"
            else "Character style name cannot be empty"
        }
        if (trimmed.length > MAX_NAME_LENGTH) {
            return "Style names must be $MAX_NAME_LENGTH characters or fewer"
        }
        val names = entries(catalogue, kind)
            .filterNot { excludingId != null && it.id == excludingId }
            .map { it.name }
        if (names.any { it.equals(trimmed, ignoreCase = true) }) {
            return if (kind == Kind.PARAGRAPH) "A style with this name already exists"
            else "A character style with this name already exists"
        }
        return null
    }

    /**
     * Guards a delete request: built-in styles are protected and the request
     * must name a style that actually exists in the catalogue.
     */
    fun validateDelete(catalogue: StyleCatalogue, kind: Kind, styleId: String): String? {
        val entry = entries(catalogue, kind).firstOrNull { it.id == styleId }
            ?: return "That style no longer exists"
        if (!entry.isDeletable) {
            return "\"${entry.name}\" is a built-in style and cannot be deleted"
        }
        return null
    }

    /**
     * Resolves the catalogue map key for [entryId]. Entries expose the
     * authored `styleId`; ODT/RTF catalogues may key the map by a different
     * internal id, so mutations must translate before touching the map.
     */
    fun catalogueKey(catalogue: StyleCatalogue, kind: Kind, entryId: String): String? = when (kind) {
        Kind.PARAGRAPH -> catalogue.paragraphStyles.keys.firstOrNull { key ->
            key == entryId || catalogue.paragraphStyles[key]?.styleId == entryId
        }

        Kind.CHARACTER -> catalogue.textStyles.keys.firstOrNull { key ->
            key == entryId || catalogue.textStyles[key]?.characterStyleId == entryId
        }
    }

    /** Human-readable name for [entryId], falling back to the id itself. */
    fun displayName(catalogue: StyleCatalogue, kind: Kind, entryId: String): String =
        entries(catalogue, kind).firstOrNull { it.id == entryId }?.name ?: entryId

    /** True when [catalogue] holds at least one style of [kind]. */
    fun hasStyles(catalogue: StyleCatalogue, kind: Kind): Boolean = when (kind) {
        Kind.PARAGRAPH -> catalogue.paragraphStyles.isNotEmpty()
        Kind.CHARACTER -> catalogue.textStyles.isNotEmpty()
    }

    /** Fallback paragraph-style rows when a document ships no catalogue. */
    fun defaultParagraphEntries(): List<Entry> = buildList {
        add(Entry(id = "Normal", name = "Normal", kind = Kind.PARAGRAPH))
        val headings = listOf(
            "Title" to Preview(fontSizePoints = 24.0, bold = true, alignment = "START"),
            "Subtitle" to Preview(fontSizePoints = 14.0, italic = true, alignment = "START"),
            "Quote" to Preview(fontSizePoints = 12.0, italic = true, alignment = "START")
        )
        headings.forEach { (name, preview) ->
            add(Entry(id = name, name = name, kind = Kind.PARAGRAPH, preview = preview))
        }
        (1..3).forEach { level ->
            add(
                Entry(
                    id = "Heading$level",
                    name = "Heading $level",
                    kind = Kind.PARAGRAPH,
                    uiPriority = 9 + level,
                    preview = Preview(
                        fontSizePoints = when (level) {
                            1 -> 18.0
                            2 -> 15.0
                            else -> 13.0
                        },
                        bold = true,
                        outlineLevel = level - 1
                    )
                )
            )
        }
    }

    private fun entryOrder(): Comparator<Entry> = compareBy<Entry>(
        { builtInRank(it.id) },
        { it.uiPriority },
        { it.name.lowercase() }
    )

    private fun builtInRank(id: String): Int = when {
        id.equals("Normal", ignoreCase = true) -> 0
        id.startsWith("Heading", ignoreCase = true) -> 1
        StyleDeletionPolicy.isDeletable(id) -> 3
        else -> 2
    }

    private fun priorityFor(id: String, outlineLevel: Int?): Int = when {
        id.equals("Normal", ignoreCase = true) -> 0
        outlineLevel != null -> 10 + (outlineLevel * 10)
        else -> DEFAULT_PRIORITY
    }

    private fun paragraphPreview(style: ParagraphStyle): Preview {
        val run = style.defaultRunStyle ?: TextStyle()
        return Preview(
            fontSizePoints = run.fontSizePoints,
            bold = run.bold == true,
            italic = run.italic == true,
            color = run.color,
            alignment = style.alignment?.name,
            outlineLevel = style.outlineLevel
        )
    }

    private fun characterPreview(style: TextStyle): Preview = Preview(
        fontSizePoints = style.fontSizePoints,
        bold = style.bold == true,
        italic = style.italic == true,
        color = style.color
    )

    private fun formatPoints(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
        return "$text pt"
    }

    private fun formatColor(value: String): String {
        val trimmed = value.trim()
        val hex = trimmed.removePrefix("#")
        return if (hex.length == 6) "#${hex.uppercase()}" else trimmed
    }
}
