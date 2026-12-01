package com.tosin.docprocessor.domain.document.model

import com.tosin.docprocessor.domain.document.model.FormulaParser.Expr
import kotlin.math.abs

/**
 * Pure formula evaluator (WF-H14). [cellValues] resolves a cell's numeric
 * value at `(row, col)` (0-based); returning null yields #VALUE! for that
 * reference. Circular references resolve through [selfRow]/[selfCol]: a
 * reference to the formula's own cell produces #CIRCULAR.
 */
object FormulaEvaluator {

    sealed interface Result {
        data class Number(val value: Double) : Result
        data class Text(val value: String) : Result
        data class Bool(val value: Boolean) : Result
        data class Error(val code: String) : Result {
            override fun toString() = code
        }
    }

    fun evaluate(
        expression: String,
        cellValues: (row: Int, col: Int) -> Double?,
        selfRow: Int = -1,
        selfCol: Int = -1
    ): Result = try {
        eval(FormulaParser.parse(expression), cellValues, selfRow, selfCol)
    } catch (e: FormulaParser.FormulaParseException) {
        Result.Error("#VALUE!")
    }

    private fun eval(
        expr: Expr,
        cells: (Int, Int) -> Double?,
        selfRow: Int,
        selfCol: Int
    ): Result = when (expr) {
        is Expr.Number -> Result.Number(expr.value)
        is Expr.Text -> Result.Text(expr.value)
        is Expr.Bool -> Result.Bool(expr.value)
        is Expr.Negate -> when (val v = eval(expr.operand, cells, selfRow, selfCol)) {
            is Result.Number -> Result.Number(-v.value)
            else -> Result.Error("#VALUE!")
        }

        is Expr.Binary -> binary(expr, cells, selfRow, selfCol)
        is Expr.CellRef -> cellValue(expr.row, expr.col, cells, selfRow, selfCol)
        is Expr.Range -> Result.Error("#VALUE!") // ranges only valid inside functions
        is Expr.Call -> call(expr, cells, selfRow, selfCol)
    }

    private fun binary(
        expr: Expr.Binary,
        cells: (Int, Int) -> Double?,
        selfRow: Int,
        selfCol: Int
    ): Result {
        val l = eval(expr.left, cells, selfRow, selfCol)
        val r = eval(expr.right, cells, selfRow, selfCol)
        if (l is Result.Error) return l
        if (r is Result.Error) return r
        if (l !is Result.Number || r !is Result.Number) return Result.Error("#VALUE!")
        return when (expr.op) {
            '+' -> Result.Number(l.value + r.value)
            '-' -> Result.Number(l.value - r.value)
            '*' -> Result.Number(l.value * r.value)
            '/' -> if (r.value == 0.0) Result.Error("#DIV/0!") else Result.Number(l.value / r.value)
            else -> Result.Error("#VALUE!")
        }
    }

    private fun cellValue(
        row: Int,
        col: Int,
        cells: (Int, Int) -> Double?,
        selfRow: Int,
        selfCol: Int
    ): Result {
        if (row == selfRow && col == selfCol) return Result.Error("#CIRCULAR")
        return cells(row, col)?.let { Result.Number(it) } ?: Result.Error("#REF!")
    }

    private fun collectNumbers(
        expr: Expr,
        cells: (Int, Int) -> Double?,
        selfRow: Int,
        selfCol: Int,
        out: MutableList<Double>
    ): Result? {
        return when (expr) {
            is Expr.Range -> {
                val (r1, c1) = minOf(expr.r1, expr.r2) to minOf(expr.c1, expr.c2)
                val (r2, c2) = maxOf(expr.r1, expr.r2) to maxOf(expr.c1, expr.c2)
                for (r in r1..r2) for (c in c1..c2) {
                    when (val v = cellValue(r, c, cells, selfRow, selfCol)) {
                        is Result.Number -> out += v.value
                        is Result.Error -> if (v.code == "#CIRCULAR") return v else Unit
                        else -> Unit
                    }
                }
                null
            }

            else -> when (val v = eval(expr, cells, selfRow, selfCol)) {
                is Result.Number -> {
                    out += v.value; null
                }

                is Result.Error -> v
                else -> Result.Error("#VALUE!")
            }
        }
    }

    private fun call(
        expr: Expr.Call,
        cells: (Int, Int) -> Double?,
        selfRow: Int,
        selfCol: Int
    ): Result {
        val values = mutableListOf<Double>()
        for (arg in expr.args) {
            val err = collectNumbers(arg, cells, selfRow, selfCol, values)
            if (err != null) return err
        }
        if (values.isEmpty()) return Result.Error("#VALUE!")
        return when (expr.name) {
            "SUM" -> Result.Number(values.sum())
            "AVERAGE" -> Result.Number(values.average())
            "MIN" -> Result.Number(values.min())
            "MAX" -> Result.Number(values.max())
            "COUNT" -> Result.Number(values.size.toDouble())
            else -> Result.Error("#VALUE!")
        }
    }
}
