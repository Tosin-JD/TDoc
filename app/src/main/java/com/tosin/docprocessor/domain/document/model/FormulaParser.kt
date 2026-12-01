package com.tosin.docprocessor.domain.document.model

/**
 * Recursive-descent parser for table formulas (WF-H14).
 *
 * Grammar:
 *   expr    := term (('+' | '-') term)*
 *   term    := factor (('*' | '/') factor)*
 *   factor  := number | string | 'TRUE' | 'FALSE' | cellRef | range | funcCall | '(' expr ')' | ('+'|'-') factor
 *   cellRef := [A-Z]+[0-9]+        (e.g. A1, BC12)
 *   range   := cellRef ':' cellRef
 *   funcCall:= NAME '(' args ')'
 *
 * The parser is pure: it produces an AST; evaluation lives in
 * [FormulaEvaluator]. Syntax problems surface as [FormulaParseException].
 */
object FormulaParser {

    sealed interface Expr {
        data class Number(val value: Double) : Expr
        data class Text(val value: String) : Expr
        data class Bool(val value: Boolean) : Expr
        data class CellRef(val row: Int, val col: Int) : Expr
        data class Range(val r1: Int, val c1: Int, val r2: Int, val c2: Int) : Expr
        data class Negate(val operand: Expr) : Expr
        data class Binary(val op: Char, val left: Expr, val right: Expr) : Expr
        data class Call(val name: String, val args: List<Expr>) : Expr
    }

    class FormulaParseException(message: String) : IllegalArgumentException(message)

    private val FUNCTIONS = setOf("SUM", "AVERAGE", "MIN", "MAX", "COUNT")

    fun parse(input: String): Expr {
        val p = Parser(input.trim())
        val expr = p.expr()
        p.skipWs()
        if (!p.atEnd()) throw FormulaParseException("Unexpected trailing input at ${p.pos}")
        return expr
    }

    private class Parser(private val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun peek() = if (atEnd()) '\u0000' else s[pos]
        fun skipWs() {
            while (!atEnd() && s[pos].isWhitespace()) pos++
        }

        fun expr(): Expr {
            var left = term()
            while (true) {
                skipWs()
                when (peek()) {
                    '+' -> {
                        pos++; left = Expr.Binary('+', left, term())
                    }

                    '-' -> {
                        pos++; left = Expr.Binary('-', left, term())
                    }

                    else -> return left
                }
            }
        }

        private fun term(): Expr {
            var left = factor()
            while (true) {
                skipWs()
                when (peek()) {
                    '*' -> {
                        pos++; left = Expr.Binary('*', left, factor())
                    }

                    '/' -> {
                        pos++; left = Expr.Binary('/', left, factor())
                    }

                    else -> return left
                }
            }
        }

        private fun factor(): Expr {
            skipWs()
            return when {
                peek() == '(' -> {
                    pos++
                    val e = expr()
                    skipWs()
                    if (peek() != ')') throw FormulaParseException("Expected ')' at $pos")
                    pos++
                    e
                }

                peek() == '+' -> {
                    pos++; factor()
                }

                peek() == '-' -> {
                    pos++; Expr.Negate(factor())
                }

                peek() == '"' -> {
                    pos++
                    val start = pos
                    while (!atEnd() && s[pos] != '"') pos++
                    if (atEnd()) throw FormulaParseException("Unterminated string at $pos")
                    val text = s.substring(start, pos)
                    pos++
                    Expr.Text(text)
                }

                else -> atom()
            }
        }

        private fun atom(): Expr {
            skipWs()
            if (atEnd()) throw FormulaParseException("Unexpected end of expression")
            val c = peek()
            if (c.isDigit() || c == '.') return number()
            if (c.isLetter()) return identifier()
            throw FormulaParseException("Unexpected character '$c' at $pos")
        }

        private fun number(): Expr {
            val start = pos
            while (!atEnd() && (s[pos].isDigit() || s[pos] == '.')) pos++
            return Expr.Number(
                s.substring(start, pos).toDoubleOrNull()
                    ?: throw FormulaParseException("Bad number at $start")
            )
        }

        private fun identifier(): Expr {
            val start = pos
            while (!atEnd() && s[pos].isLetterOrDigit()) pos++
            val word = s.substring(start, pos).uppercase()
            skipWs()
            // Function call?
            if (peek() == '(') {
                if (word !in FUNCTIONS) throw FormulaParseException("Unknown function $word")
                pos++
                val args = mutableListOf<Expr>()
                skipWs()
                if (peek() != ')') {
                    while (true) {
                        args += expr()
                        skipWs()
                        when (peek()) {
                            ',' -> {
                                pos++; continue
                            }

                            ')' -> break
                            else -> throw FormulaParseException("Expected ',' or ')' at $pos")
                        }
                    }
                }
                if (peek() != ')') throw FormulaParseException("Expected ')' at $pos")
                pos++
                return Expr.Call(word, args)
            }
            // Cell reference A1-style.
            val match = Regex("^([A-Z]+)([0-9]+)$").matchEntire(word)
                ?: throw FormulaParseException("Unknown identifier $word")
            val colLetters = match.groupValues[1]
            val rowNum = match.groupValues[2].toInt()
            var col = 0
            colLetters.forEach { col = col * 26 + (it - 'A' + 1) }
            // Range?
            skipWs()
            if (peek() == ':') {
                pos++
                val r2Start = pos
                val end = identifier()
                if (end !is Expr.CellRef) throw FormulaParseException("Bad range end at $pos")
                return Expr.Range(rowNum - 1, col - 1, end.row - 1, end.col - 1)
            }
            return Expr.CellRef(rowNum - 1, col - 1)
        }
    }
}
