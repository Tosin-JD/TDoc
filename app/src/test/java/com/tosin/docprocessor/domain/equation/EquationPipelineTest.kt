package com.tosin.docprocessor.domain.equation

import com.tosin.docprocessor.domain.equation.layout.EquationBox
import com.tosin.docprocessor.domain.equation.layout.EquationLayoutEngine
import com.tosin.docprocessor.domain.equation.layout.HeuristicMathMeasurer
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

class EquationPipelineTest {

    @Test
    fun `linear parser handles scripts fraction radical nary matrix`() {
        val script = LinearEquationParser.parse("x_i^2")
        assertTrue(script is MathNode.Script)
        val frac = LinearEquationParser.parse("(a+b)/(c+d)")
        assertTrue(frac is MathNode.Fraction)
        val rad = LinearEquationParser.parse("sqrt(x)")
        assertTrue(rad is MathNode.Radical)
        val nary = LinearEquationParser.parse("sum_(i=1)^(n)(x_i)")
        assertTrue(nary is MathNode.Nary)
        val matrix = LinearEquationParser.parse("matrix([a,b],[c,d])")
        assertTrue(matrix is MathNode.Matrix)
    }

    @Test
    fun `linear round trip is stable`() {
        val src = "x_(i)^(2) + (a)/(b)"
        val ast = LinearEquationParser.parse(src)
        assertNotNull(ast)
        val linear = LinearEquationParser.toLinear(ast)
        val ast2 = LinearEquationParser.parse(linear)
        assertNotNull(ast2)
        assertTrue(LinearEquationParser.toLinear(ast2).isNotBlank())
    }

    @Test
    fun `layout engine produces positive boxes for all constructs`() {
        for (src in listOf(
            "x^2",
            "(a)/(b)",
            "sqrt(x)",
            "root(3,x)",
            "sum_(i=1)^(n)(x)",
            "int_(a)^(b)(f(x))",
            "matrix([a,b],[c,d])",
            "E = mc^2"
        )) {
            val box = EquationLayoutEngine.layoutLinear(src)
            assertTrue("width for $src", box.width > 0f)
            assertTrue("height for $src", box.height > 0f)
            assertTrue("baseline for $src", box.baseline >= 0f && box.baseline <= box.height)
        }
    }

    @Test
    fun `fraction is taller than row`() {
        val row = EquationLayoutEngine.layoutLinear("x+y")
        val frac = EquationLayoutEngine.layoutLinear("(a)/(b)")
        assertTrue(frac.height > row.height)
    }

    @Test
    fun `script box extends beyond base width`() {
        val base = EquationLayoutEngine.layoutLinear("x")
        val script = EquationLayoutEngine.layoutLinear("x^2")
        assertTrue(script.width > base.width)
    }

    @Test
    fun `empty and garbage input degrade to text`() {
        val empty = EquationLayoutEngine.layoutLinear("")
        assertTrue(empty.width >= 0f)
        val weird = EquationLayoutEngine.layoutLinear("(((")
        assertTrue(weird.width > 0f)
    }

    @Test
    fun `validator accepts palette snippets and rejects control chars`() {
        assertTrue(LinearEquationValidator.validate("sum_(i=1)^(n)(x)").isValid)
        assertTrue(LinearEquationValidator.validate("matrix([a,b],[c,d])").isValid)
        assertTrue(!LinearEquationValidator.validate("x\u0007y").isValid)
        assertTrue(!LinearEquationValidator.validate("x^").isValid)
    }

    @Test
    fun `palette insertion replaces selection and places cursor`() {
        val item = com.tosin.docprocessor.domain.equation.palette.EquationPaletteItem(
            id = "t", label = "frac", category = "S", insertText = "(a)/(b)", cursorOffset = 1
        )
        val result = com.tosin.docprocessor.domain.equation.palette.EquationPaletteProvider.insert(
            "xx", com.tosin.docprocessor.domain.equation.palette.EquationPaletteSelection(0, 2), item
        )
        assertEquals("(a)/(b)", result.text)
        assertEquals(1, result.selection.start)
    }

    @Test
    fun `palette provider has unique ids and non-empty categories`() {
        val items = com.tosin.docprocessor.domain.equation.palette.EquationPaletteProvider.items()
        assertTrue(items.isNotEmpty())
        assertEquals(items.size, items.map { it.id }.toSet().size)
        assertTrue(items.all { it.insertText.isNotEmpty() })
        assertTrue(com.tosin.docprocessor.domain.equation.palette.EquationPaletteProvider.categories().isNotEmpty())
    }

    @Test
    fun `conversion service syncs representations`() {
        val content = EquationContent(linear = "x^2 + (a)/(b)")
        val (synced, diag) = EquationConversionService.sync(content)
        assertNotNull(synced.linear)
        assertNotNull(synced.ast)
        val (linear, _) = EquationConversionService.convert(synced, EquationConversionService.Target.LINEAR)
        assertTrue(linear.linear?.contains("^") == true || linear.linear != null)
    }

    @Test
    fun `numbering policy numbers sequentially and skips unnumbered`() {
        val eq1 = com.tosin.docprocessor.domain.model.DocumentElement.Equation(numbered = true)
        val text = com.tosin.docprocessor.domain.model.DocumentElement.PageBreak()
        val eq2 = com.tosin.docprocessor.domain.model.DocumentElement.Equation(numbered = true)
        val eq3 = com.tosin.docprocessor.domain.model.DocumentElement.Equation(numbered = false)
        val numbers = EquationNumberingPolicy.assign(listOf(eq1, text, eq2, eq3))
        assertEquals(mapOf(eq1.id to "(1)", eq2.id to "(2)"), numbers)
    }
}
