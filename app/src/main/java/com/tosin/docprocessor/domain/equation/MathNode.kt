package com.tosin.docprocessor.domain.equation

/** Lightweight math AST for supported constructs (WF-P2/P4 subset). */
sealed interface MathNode {
    data class Text(val value: String) : MathNode
    data class Row(val children: List<MathNode>) : MathNode
    data class Group(val child: MathNode) : MathNode
    data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode
    data class Radical(val degree: MathNode? = null, val radicand: MathNode) : MathNode
    data class Script(val base: MathNode, val sub: MathNode? = null, val sup: MathNode? = null) : MathNode
    enum class NaryOp { SUM, INTEGRAL, PRODUCT }
    data class Nary(
        val op: NaryOp,
        val lower: MathNode? = null,
        val upper: MathNode? = null,
        val body: MathNode? = null
    ) : MathNode

    data class Matrix(val rows: List<List<MathNode>>) : MathNode
}

/** Diagnostics from a conversion: human-readable warnings and a lossy flag. */
data class EquationConversionDiagnostics(
    val warnings: List<String> = emptyList(),
    val lossy: Boolean = false
) {
    companion object {
        val Empty = EquationConversionDiagnostics()
    }
}

/** Canonical editable equation content (WF-P1/P5). */
data class EquationContent(
    val linear: String? = null,
    val latex: String? = null,
    val omml: String? = null,
    val sourceUri: String? = null,
    val ast: MathNode? = null
) {
    fun preferredDisplay(): String = EquationContentDefaults.preferredDisplay(linear, latex, omml)
}
