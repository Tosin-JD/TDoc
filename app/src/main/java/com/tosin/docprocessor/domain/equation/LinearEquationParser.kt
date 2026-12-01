package com.tosin.docprocessor.domain.equation

/**
 * Pure linear <-> AST conversions for a practical subset (WF-P4/P5).
 * Syntax (subset):
 * - scripts: base^sup, base_sub, base_sub^sup (group with (...) or { })
 * - fraction: (num)/(den)
 * - sqrt: sqrt(x), root(n,x)
 * - n-ary: sum_(low)^(up)(body), int_(low)^(up)(body), prod_(low)^(up)(body)
 * - matrix: matrix([a,b],[c,d])
 */
object LinearEquationParser {

    /** Parses [input] into a [MathNode]; returns null for blank/unparseable text. */
    fun parse(input: String?): MathNode? {
        val text = LinearEquationValidator.normalize(input)
        if (text.isEmpty()) return null
        return runCatching { Parser(text).parseExpression() }.getOrNull()
    }

    /** Projects [node] back to canonical linear syntax; empty string for null. */
    fun toLinear(node: MathNode?): String = when (node) {
        null -> ""
        is MathNode.Text -> node.value
        is MathNode.Row -> node.children.joinToString("") { toLinear(it) }
        is MathNode.Group -> "(${toLinear(node.child)})"
        is MathNode.Fraction -> "(${toLinear(node.numerator)})/(${toLinear(node.denominator)})"
        is MathNode.Radical -> if (node.degree == null) "sqrt(${toLinear(node.radicand)})"
        else "root(${toLinear(node.degree)},${toLinear(node.radicand)})"

        is MathNode.Script -> buildString {
            append(wrapBase(node.base))
            node.sub?.let { append("_").append(wrapScript(it)) }
            node.sup?.let { append("^").append(wrapScript(it)) }
        }

        is MathNode.Nary -> {
            val name = when (node.op) {
                MathNode.NaryOp.SUM -> "sum"
                MathNode.NaryOp.INTEGRAL -> "int"
                MathNode.NaryOp.PRODUCT -> "prod"
            }
            buildString {
                append(name)
                node.lower?.let { append("_").append(wrapScript(it)) }
                node.upper?.let { append("^").append(wrapScript(it)) }
                node.body?.let { append(wrapScript(it)) }
            }
        }

        is MathNode.Matrix -> "matrix(${node.rows.joinToString(",") { row -> "[${row.joinToString(",") { toLinear(it) }}]" }})"
    }

    private fun wrapBase(node: MathNode): String = when (node) {
        is MathNode.Text -> if (node.value.length <= 1) node.value else "(${node.value})"
        is MathNode.Group, is MathNode.Row -> "(${toLinear(node)})"
        else -> "(${toLinear(node)})"
    }

    private fun wrapScript(node: MathNode): String = when (node) {
        is MathNode.Text -> if (node.value.length == 1) node.value else "(${node.value})"
        else -> "(${toLinear(node)})"
    }

    private class Parser(private val src: String) {
        var i = 0
        fun parseExpression(stop: Set<Char> = emptySet()): MathNode {
            val parts = mutableListOf<MathNode>()
            while (i < src.length && src[i] !in stop) {
                val atom = parseAtom(stop) ?: break
                parts += parsePostfix(atom, stop)
            }
            return when (parts.size) {
                0 -> MathNode.Text("")
                1 -> parts[0]
                else -> MathNode.Row(parts)
            }
        }

        private fun parseAtom(stop: Set<Char>): MathNode? {
            skipWs()
            if (i >= src.length || src[i] in stop) return null
            val c = src[i]
            return when {
                c == '(' || c == '{' || c == '[' -> {
                    val close = if (c == '(') ')' else if (c == '{') '}' else ']'
                    i++
                    val inner = parseExpression(setOf(close))
                    if (i < src.length && src[i] == close) i++
                    MathNode.Group(inner)
                }

                c.isLetter() -> parseWordOrFunction(stop)
                c.isDigit() -> parseNumber()
                else -> {
                    i++; MathNode.Text(c.toString())
                }
            }
        }

        private fun parseWordOrFunction(stop: Set<Char>): MathNode {
            val start = i
            while (i < src.length && (src[i].isLetterOrDigit())) i++
            val word = src.substring(start, i)
            return when (word.lowercase()) {
                "sqrt" -> {
                    skipWs(); if (peek() == '(') {
                        i++;
                        val inner = parseExpression(setOf(')')); if (peek() == ')') i++
                        MathNode.Radical(radicand = inner)
                    } else MathNode.Text(word)
                }

                "root" -> {
                    skipWs(); if (peek() == '(') {
                        i++
                        val degree = parseExpression(setOf(',', ')'))
                        if (peek() == ',') i++
                        val rad = parseExpression(setOf(')'))
                        if (peek() == ')') i++
                        MathNode.Radical(degree = degree, radicand = rad)
                    } else MathNode.Text(word)
                }

                "matrix" -> parseMatrix() ?: MathNode.Text(word)
                "sum", "int", "prod" -> MathNode.Text(word) // n-ary handled in postfix if followed by scripts
                else -> MathNode.Text(word)
            }
        }

        private fun parseMatrix(): MathNode? {
            skipWs(); if (peek() != '(') return null
            i++
            val rows = mutableListOf<List<MathNode>>()
            while (i < src.length && src[i] != ')') {
                skipWs()
                if (peek() == '[') {
                    i++
                    val cells = mutableListOf<MathNode>()
                    while (i < src.length && src[i] != ']') {
                        cells += parseExpression(setOf(',', ']'))
                        if (peek() == ',') i++
                    }
                    if (peek() == ']') i++
                    rows += cells
                } else if (peek() == ',') {
                    i++
                } else {
                    // fallback single row content
                    rows += listOf(parseExpression(setOf(',', ')')))
                    if (peek() == ',') i++
                }
                skipWs()
            }
            if (peek() == ')') i++
            return if (rows.isEmpty()) null else MathNode.Matrix(rows)
        }

        private fun parseNumber(): MathNode {
            val start = i
            while (i < src.length && (src[i].isDigit() || src[i] == '.')) i++
            return MathNode.Text(src.substring(start, i))
        }

        private fun parsePostfix(base: MathNode, stop: Set<Char>): MathNode {
            var current = base
            // fraction (group)/(group)
            skipWs()
            if (current is MathNode.Group && peek() == '/') {
                val save = i
                i++
                skipWs()
                val den = parseAtom(stop)
                if (den is MathNode.Group) {
                    return MathNode.Fraction(current.child, den.child)
                } else {
                    i = save
                }
            }
            // n-ary operator word followed by scripts/body
            if (current is MathNode.Text) {
                val op = when (current.value.lowercase()) {
                    "sum" -> MathNode.NaryOp.SUM
                    "int" -> MathNode.NaryOp.INTEGRAL
                    "prod" -> MathNode.NaryOp.PRODUCT
                    else -> null
                }
                if (op != null) {
                    var sub: MathNode? = null
                    var sup: MathNode? = null
                    skipWs()
                    if (peek() == '_') {
                        i++; sub = parseScriptArg(stop)
                    }
                    skipWs()
                    if (peek() == '^') {
                        i++; sup = parseScriptArg(stop)
                    }
                    skipWs()
                    val body =
                        if (i < src.length && src[i] !in stop && src[i] != '_' && src[i] != '^') parseAtom(stop)?.let {
                            parsePostfix(
                                it,
                                stop
                            )
                        } else null
                    return MathNode.Nary(op, sub, sup, body)
                }
            }
            // scripts
            var sub: MathNode? = null
            var sup: MathNode? = null
            var changed = false
            while (true) {
                skipWs()
                when (peek()) {
                    '_' -> {
                        i++; sub = parseScriptArg(stop); changed = true
                    }

                    '^' -> {
                        i++; sup = parseScriptArg(stop); changed = true
                    }

                    else -> break
                }
            }
            return if (changed) MathNode.Script(current, sub, sup) else current
        }

        private fun parseScriptArg(stop: Set<Char>): MathNode {
            skipWs()
            return when (peek()) {
                '(', '{', '[' -> parseAtom(stop) ?: MathNode.Text("")
                else -> {
                    if (i < src.length) {
                        val c = src[i]; i++; MathNode.Text(c.toString())
                    } else MathNode.Text("")
                }
            }
        }

        private fun skipWs() {
            while (i < src.length && src[i].isWhitespace()) i++
        }

        private fun peek(): Char? = src.getOrNull(i)
    }
}
