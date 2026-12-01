package com.tosin.docprocessor.domain.document

/**
 * Parses a raw field instruction into its kind and ordered switch arguments
 * (WF-L1). Handles the Word/DOCX/RTF/DOC instruction grammar:
 *
 * ```
 * PAGE
 * TOC \o "1-3" \h \z \u
 * DATE \@ "yyyy-MM-dd"
 * STYLEREF "Heading 1"
 * MERGEFIELD FirstName
 * ```
 *
 * Switches are stored without the leading `\` (`o`, `h`, `@`, `*`). A bare
 * switch maps to `"true"`; a switch with a quoted or bare argument maps to
 * that argument. Positional arguments that are not switches (e.g. the style
 * name in `STYLEREF "…"` or the field name in `MERGEFIELD …`) are stored
 * under `arg0`, `arg1`, … so consumers can rely on a stable key set.
 */
object FieldInstructionParser {

    data class Parsed(
        val kind: String?,
        val instruction: String,
        val arguments: Map<String, String>
    )

    /** `\x`, `\x "arg"` or `\x arg`; a following `\switch` is never an arg. */
    private val SWITCH = Regex("""\\([A-Za-z@*])(?:\s+"([^"]*)"|\s+([^\s\\]\S*))?""")

    /** Quoted strings or bare tokens for positional (non-switch) arguments. */
    private val POSITIONAL = Regex(""""([^"]*)"|(\S+)""")

    /**
     * @param instruction raw instruction text, e.g. `TOC \o "1-3" \h`.
     * @param kindOverride explicit kind when the instruction does not start
     *        with one (ODF `text:page-number`, RTF `fldinst` variants).
     */
    fun parse(instruction: String, kindOverride: String? = null): Parsed {
        val trimmed = instruction.trim()
        if (trimmed.isEmpty()) {
            return Parsed(kindOverride?.uppercase(), "", emptyMap())
        }
        var kind = kindOverride?.uppercase()
        var rest = trimmed
        if (kind == null) {
            val first = trimmed.substringBefore(' ').substringBefore('\\').trim()
            if (first.isNotEmpty() && first.all { it.isLetterOrDigit() }) {
                kind = first.uppercase()
                rest = trimmed.substring(first.length).trimStart()
            }
        } else {
            // Strip a leading kind token when it matches the override.
            val upper = trimmed.uppercase()
            if (upper.startsWith(kind)) {
                rest = trimmed.substring(kind.length).trimStart()
            }
        }

        val arguments = LinkedHashMap<String, String>()
        var positional = 0
        var cursor = 0
        SWITCH.findAll(rest).forEach { match ->
            // Text before the switch may hold positional arguments
            // (e.g. `"Heading 1"` in `STYLEREF "Heading 1"`).
            positional += collectPositional(
                rest.substring(cursor, match.range.first), arguments, positional
            )
            val switch = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty { match.groupValues[3] }
            arguments[switch] = value.ifEmpty { "true" }
            cursor = match.range.last + 1
        }
        collectPositional(rest.substring(cursor), arguments, positional)
        return Parsed(kind, trimmed, arguments)
    }

    /** Adds `argN` entries for each positional token; returns the count added. */
    private fun collectPositional(
        text: String,
        arguments: MutableMap<String, String>,
        startIndex: Int
    ): Int {
        var index = startIndex
        POSITIONAL.findAll(text).forEach { match ->
            val value = match.groupValues[1].ifEmpty { match.groupValues[2] }
                .trim('"')
            if (value.isNotEmpty()) {
                arguments["arg$index"] = value
                index++
            }
        }
        return index - startIndex
    }

    /** Convenience: kind of an instruction without building the full parse. */
    fun kindOf(instruction: String): String? =
        parse(instruction).kind

    /** True when the instruction carries a `\* \locked`-style lock switch. */
    fun isLocked(instruction: String): Boolean {
        val args = parse(instruction).arguments
        return args["*"]?.contains("locked", ignoreCase = true) == true ||
                instruction.contains(Regex("""\\\*\s*\\?locked\b""", RegexOption.IGNORE_CASE))
    }
}
