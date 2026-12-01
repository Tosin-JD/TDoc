package com.tosin.docprocessor.domain.document

/**
 * Field-code grammar validation for the field-code editor (WF-L4). Pure and
 * JVM-testable; unknown kinds are allowed with a warning so macro/custom
 * fields are never blocked.
 */
object FieldCodePolicy {

    data class FieldCodeValidation(
        val ok: Boolean,
        val message: String? = null,
        /** `true` when the code parses but uses constructs we cannot evaluate. */
        val unsupported: Boolean = false
    ) {
        companion object {
            val OK = FieldCodeValidation(ok = true)
            fun invalid(message: String) = FieldCodeValidation(ok = false, message = message)
            fun warning(message: String) =
                FieldCodeValidation(ok = true, message = message, unsupported = true)
        }
    }

    /** Field kinds with a fixed, argument-free grammar. */
    private val SIMPLE_KINDS = setOf("PAGE", "NUMPAGES", "SECTION", "SECTIONPAGES")

    /** TOC switches recognised by Word (`\o`, `\h`, `\z`, `\u`, `\n`, `\c`, `\b`, …). */
    private val TOC_SWITCHES = setOf(
        "o", "h", "z", "u", "n", "c", "b", "f", "p", "s", "t", "w", "x", "y"
    )

    /**
     * Validates [code] (the editable instruction, e.g. `PAGE`, `TOC \o "1-3"`).
     * [kind] is the parsed field kind when known; `null` means the kind is
     * derived from the first token of [code].
     */
    fun validate(code: String, kind: String? = null): FieldCodeValidation {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return FieldCodeValidation.invalid("Field code is empty.")
        val effectiveKind = (kind ?: trimmed.substringBefore(' ').substringBefore('\\'))
            .trim().uppercase()

        return when (effectiveKind) {
            in SIMPLE_KINDS -> {
                if (trimmed == effectiveKind) FieldCodeValidation.OK
                else FieldCodeValidation.invalid("$effectiveKind takes no arguments.")
            }

            "STYLEREF" -> {
                val rest = trimmed.removePrefix(effectiveKind).trim()
                if (rest.matches(Regex("""^"[^"]+"$"""))) FieldCodeValidation.OK
                else FieldCodeValidation.invalid("STYLEREF requires a quoted style name.")
            }

            "DATE", "TIME" -> {
                val rest = trimmed.removePrefix(effectiveKind).trim()
                if (rest.isEmpty()) FieldCodeValidation.OK
                else if (rest.matches(Regex("""^\\@\s*"[^"]+"$"""))) FieldCodeValidation.OK
                else FieldCodeValidation.invalid("Use \\@ \"format\" for date/time arguments.")
            }

            "TOC" -> validateToc(trimmed.removePrefix(effectiveKind).trim())
            "INDEX", "CITATION", "REF", "PAGEREF", "NOTEREF", "MERGEFIELD" ->
                FieldCodeValidation.warning("Field kind $effectiveKind has limited support.")

            else -> FieldCodeValidation.warning("Unrecognised field kind '$effectiveKind'.")
        }
    }

    private fun validateToc(args: String): FieldCodeValidation {
        if (args.isEmpty()) return FieldCodeValidation.OK
        // Tokenise into switches: `\o "1-3"` or bare `\h`.
        val tokens = Regex("""\\([A-Za-z])(?:\s+"([^"]*)"|\s+(\S+))?""").findAll(args)
            .map { it.groupValues }.toList()
        if (tokens.isEmpty()) {
            return FieldCodeValidation.invalid("TOC arguments must be switches like \\o \"1-3\".")
        }
        tokens.forEach { groups ->
            val switch = groups[1].lowercase()
            if (switch !in TOC_SWITCHES) {
                return FieldCodeValidation.invalid("Unsupported TOC switch '\\$switch'.")
            }
            val value = groups.getOrNull(2)?.takeIf { it.isNotEmpty() }
                ?: groups.getOrNull(3)?.takeIf { it.isNotEmpty() }
            if (switch == "o" && value != null && !value.matches(Regex("""^\d+-\d+$"""))) {
                return FieldCodeValidation.invalid("TOC \\o expects a level range like \"1-3\".")
            }
        }
        return FieldCodeValidation.OK
    }
}
