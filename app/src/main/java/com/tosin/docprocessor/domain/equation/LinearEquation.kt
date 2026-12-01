package com.tosin.docprocessor.domain.equation

/** Validation/normalization result for linear equation input (WF-P1). */
data class LinearEquationValidation(
    val isValid: Boolean,
    val normalized: String,
    val errors: List<LinearEquationError> = emptyList()
)

data class LinearEquationError(
    val message: String,
    val index: Int? = null
)

/**
 * Pure, dependency-free linear equation syntax helpers (WF-P1).
 *
 * Supported subset (UnicodeMath-inspired, intentionally small):
 * - identifiers/numbers, whitespace
 * - operators: + - = * / < > ≤ ≥ ≠ ± · × ÷ and common ASCII punctuation
 * - grouping: ( ) [ ] { }
 * - scripts: ^ and _ (with grouped operands in parentheses/braces)
 * - common function-like names: sqrt, root, sum, int, lim, frac, matrix tokens
 * - symbols inserted by palette (Unicode math letters/symbols)
 *
 * This is a pragmatic validator for authoring; unsupported constructs are not
 * rejected unless structurally malformed (unbalanced delimiters, dangling scripts).
 */
object LinearEquationValidator {

    private val allowedSpecial = setOf(
        '+', '-', '=', '*', '/', '^', '_', '(', ')', '[', ']', '{', '}', ',', '.', '|',
        ' ', '\t', '\n', '\r', '\'', '"', ':', ';', '!', '?', '%', '&', '\\',
        '≤', '≥', '≠', '±', '·', '×', '÷', '→', '←', '↔', '⇒', '⇔',
        '∑', '∏', '∫', '√', '∞', '∂', '∇', '∈', '∉', '⊂', '⊃', '⊆', '⊇',
        '≈', '≡', '∝', '°', '′', '″', '·', '⋯', '…'
    )

    fun normalize(input: String?): String = (input ?: "").trim()

    fun validate(input: String?): LinearEquationValidation {
        val normalized = normalize(input)
        if (normalized.isEmpty()) {
            return LinearEquationValidation(true, normalized)
        }
        val errors = mutableListOf<LinearEquationError>()
        // Allow letters/digits from any script and common math symbols; reject control chars.
        normalized.forEachIndexed { index, c ->
            val ok = c.isLetterOrDigit() || c in allowedSpecial || c.category == CharCategory.MATH_SYMBOL ||
                c.category == CharCategory.OTHER_SYMBOL || c.category == CharCategory.MODIFIER_SYMBOL ||
                c.category == CharCategory.CURRENCY_SYMBOL
            if (!ok || c.isISOControl()) {
                errors += LinearEquationError("Unsupported character '$c'", index)
            }
        }
        checkDelimiters(normalized, errors)
        checkDanglingScripts(normalized, errors)
        return LinearEquationValidation(errors.isEmpty(), normalized, errors)
    }

    private fun checkDelimiters(text: String, errors: MutableList<LinearEquationError>) {
        val stack = ArrayDeque<Pair<Char, Int>>()
        val pairs = mapOf(')' to '(', ']' to '[', '}' to '{')
        text.forEachIndexed { i, c ->
            when (c) {
                '(', '[', '{' -> stack.addLast(c to i)
                ')', ']', '}' -> {
                    val open = pairs[c]
                    val top = stack.lastOrNull()
                    if (top == null || top.first != open) {
                        errors += LinearEquationError("Unmatched closing '$c'", i)
                    } else {
                        stack.removeLast()
                    }
                }
            }
        }
        stack.forEach { (_, i) -> errors += LinearEquationError("Unmatched opening '${text[i]}'", i) }
    }

    private fun checkDanglingScripts(text: String, errors: MutableList<LinearEquationError>) {
        val t = text.trimEnd()
        if (t.isEmpty()) return
        val last = t.last()
        if (last == '^' || last == '_') {
            errors += LinearEquationError("Script '$last' is missing an operand", t.lastIndex)
        }
    }
}

/** Small helpers for displaying/saving equations consistently. */
object EquationContentDefaults {
    const val DEFAULT_LINEAR: String = "E = mc^2"

    fun preferredDisplay(linear: String?, latex: String?, omml: String?): String {
        LinearEquationValidator.normalize(linear).takeIf { it.isNotEmpty() }?.let { return it }
        latex?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        omml?.let { stripEquationMarkup(it) }?.takeIf { it.isNotEmpty() }?.let { return it }
        return "Equation"
    }

    fun stripEquationMarkup(xml: String): String =
        xml.replace(Regex("<[^>]+>"), "").replace(Regex("\\s+"), " ").trim()
}
