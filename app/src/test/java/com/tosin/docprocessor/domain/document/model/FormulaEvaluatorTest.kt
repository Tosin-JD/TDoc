package com.tosin.docprocessor.domain.document.model

import com.tosin.docprocessor.domain.document.model.FormulaEvaluator.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-H14: formula parser + evaluator. */
class FormulaEvaluatorTest {

    private fun num(expr: String, cells: (Int, Int) -> Double? = { _, _ -> null }): Double =
        (FormulaEvaluator.evaluate(expr, cells) as Result.Number).value

    @Test
    fun evaluatesSimpleAdd() {
        assertEquals(3.0, num("1 + 2"), 0.001)
    }

    @Test
    fun evaluatesSumRange() {
        val cells: (Int, Int) -> Double? = { r, _ -> (r + 1).toDouble() }
        assertEquals(6.0, num("SUM(A1:A3)", cells), 0.001)
    }

    @Test
    fun evaluatesAverageMinMaxCount() {
        assertEquals(4.0, num("AVERAGE(2,4,6)"), 0.001)
        assertEquals(2.0, num("MIN(2,4,6)"), 0.001)
        assertEquals(6.0, num("MAX(2,4,6)"), 0.001)
        assertEquals(3.0, num("COUNT(2,4,6)"), 0.001)
    }

    @Test
    fun evaluatesPrecedenceAndParentheses() {
        assertEquals(14.0, num("2 + 3 * 4"), 0.001)
        assertEquals(20.0, num("(2 + 3) * 4"), 0.001)
    }

    @Test
    fun divByZeroReturnsError() {
        val r = FormulaEvaluator.evaluate("1 / 0", cellValues = { _, _ -> null })
        assertTrue(r is Result.Error && r.code == "#DIV/0!")
    }

    @Test
    fun evaluatesCellReference() {
        val cells: (Int, Int) -> Double? = { r, c -> if (r == 0 && c == 0) 42.0 else null }
        assertEquals(43.0, num("A1 + 1", cells), 0.001)
    }

    @Test
    fun detectsCircularReference() {
        val r = FormulaEvaluator.evaluate(
            "A1 + 1",
            cellValues = { _, _ -> null },
            selfRow = 0,
            selfCol = 0
        )
        assertTrue(r is Result.Error && r.code == "#CIRCULAR")
    }

    @Test
    fun parseRejectsUnknownFunctionAndMalformed() {
        listOf("FOO()", "1 +", "SUM(", "1 +").forEach { expr ->
            val r = FormulaEvaluator.evaluate(expr, cellValues = { _, _ -> null })
            assertTrue("$expr should fail", r is Result.Error)
        }
    }
}
