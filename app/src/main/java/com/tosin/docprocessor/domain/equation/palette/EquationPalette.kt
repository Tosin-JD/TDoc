package com.tosin.docprocessor.domain.equation.palette

data class EquationPaletteItem(
    val id: String,
    val label: String,
    val category: String,
    val insertText: String,
    val cursorOffset: Int = insertText.length,
    val description: String = label
)

data class EquationPaletteSelection(val start: Int, val end: Int = start)

data class EquationPaletteInsertion(
    val text: String,
    val selection: EquationPaletteSelection
)

object EquationPaletteProvider {
    fun categories(): List<String> = listOf(
        "Basic", "Greek", "Operators", "Relations", "Arrows", "Structures"
    )

    fun items(): List<EquationPaletteItem> = buildList {
        fun add(cat: String, id: String, label: String, insert: String, cursor: Int = insert.length, desc: String = label) {
            add(
                EquationPaletteItem(
                    id = "$cat:$id",
                    label = label,
                    category = cat,
                    insertText = insert,
                    cursorOffset = cursor,
                    description = desc
                )
            )
        }
        // Basic
        listOf("x", "y", "n", "i", "a", "b").forEach { add("Basic", it, it, it) }
        listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9").forEach { add("Basic", it, it, it) }
        listOf("+", "-", "=", "(", ")", "[", "]", ",", ".").forEach { add("Basic", it, it, it) }
        add("Basic", "pi", "π", "π")
        add("Basic", "deg", "°", "°")
        add("Basic", "inf", "∞", "∞")

        // Greek
        listOf(
            "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε",
            "theta" to "θ", "lambda" to "λ", "mu" to "μ", "sigma" to "σ", "phi" to "φ",
            "omega" to "ω", "Delta" to "Δ", "Sigma" to "Σ", "Omega" to "Ω"
        ).forEach { (id, sym) -> add("Greek", id, sym, sym) }

        // Operators
        listOf("×" to "×", "÷" to "÷", "·" to "·", "±" to "±", "√" to "√", "∑" to "∑", "∏" to "∏", "∫" to "∫", "∂" to "∂", "∇" to "∇")
            .forEach { (id, s) -> add("Operators", id, s, s) }

        // Relations
        listOf("≤" to "≤", "≥" to "≥", "≠" to "≠", "≈" to "≈", "≡" to "≡", "∈" to "∈", "∉" to "∉", "⊂" to "⊂", "⊆" to "⊆", "∝" to "∝")
            .forEach { (id, s) -> add("Relations", id, s, s) }

        // Arrows
        listOf("→" to "→", "←" to "←", "↔" to "↔", "⇒" to "⇒", "⇔" to "⇔")
            .forEach { (id, s) -> add("Arrows", id, s, s) }

        // Structures (WF-P4-aligned templates)
        add("Structures", "frac", "Fraction", "(a)/(b)", 1, "Fraction (a)/(b)")
        add("Structures", "sqrt", "√x", "sqrt(x)", 5, "Square root")
        add("Structures", "root", "ⁿ√x", "root(n,x)", 5, "Nth root")
        add("Structures", "sup", "x^n", "x^(n)", 3, "Superscript")
        add("Structures", "sub", "x_n", "x_(n)", 3, "Subscript")
        add("Structures", "subsup", "x_n^m", "x_(n)^(m)", 3, "Sub + superscript")
        add("Structures", "sum", "∑", "sum_(i=1)^(n)(x)", 5, "Summation")
        add("Structures", "int", "∫", "int_(a)^(b)(f(x))", 5, "Integral")
        add("Structures", "matrix2", "Matrix 2x2", "matrix([a,b],[c,d])", 8, "2x2 matrix")
    }

    fun insert(text: String, selection: EquationPaletteSelection, item: EquationPaletteItem): EquationPaletteInsertion {
        val start = selection.start.coerceIn(0, text.length)
        val end = selection.end.coerceIn(0, text.length)
        val from = minOf(start, end)
        val to = maxOf(start, end)
        val newText = text.substring(0, from) + item.insertText + text.substring(to)
        val cursor = (from + item.cursorOffset.coerceIn(0, item.insertText.length)).coerceIn(0, newText.length)
        return EquationPaletteInsertion(newText, EquationPaletteSelection(cursor, cursor))
    }
}
