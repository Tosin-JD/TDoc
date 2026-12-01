package com.tosin.docprocessor.domain.equation.layout

/**
 * Measures a single-line text run. Implementations must be deterministic.
 */
fun interface MathMeasurer {
    /** Advance width of [text] rendered at [fontSizePt]. */
    fun measureWidthPt(text: String, fontSizePt: Float): Float
}

/**
 * Fallback measurer used when no platform measurer is available (JVM unit
 * tests, sizing estimates). Approximates glyph advance as 0.5em per char.
 */
object HeuristicMathMeasurer : MathMeasurer {
    override fun measureWidthPt(text: String, fontSizePt: Float): Float =
        text.length * fontSizePt * 0.5f
}

/** Equation style knobs; defaults approximate a 12pt document equation. */
data class EquationStyle(
    val fontSizePt: Float = 12f,
    /** Script (sub/superscript) scale relative to base size. */
    val scriptScale: Float = 0.7f,
    /** Fraction operand scale relative to base size. */
    val fractionScale: Float = 0.85f,
    /** N-ary limit scale relative to base size. */
    val naryLimitScale: Float = 0.8f,
    /** Matrix cell padding in pt. */
    val matrixPaddingPt: Float = 4f,
    /** Minimum fraction bar thickness in pt. */
    val fractionBarMinPt: Float = 0.8f
) {
    init {
        require(fontSizePt > 0f) { "fontSizePt must be positive" }
    }
}

/**
 * A laid-out equation box. [baseline] is the distance from the top edge of the
 * box to the text baseline; [height] is the total box height. Composite boxes
 * carry their children's offsets so renderers can place them recursively
 * without re-deriving layout rules.
 */
sealed interface EquationBox {
    val width: Float
    val height: Float

    /** Distance from box top to the baseline (pt). */
    val baseline: Float

    /** Leaf text run. */
    data class Leaf(
        val text: String,
        val fontSize: Float,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox

    /** Horizontal sequence of boxes sharing one baseline. */
    data class Row(
        val children: List<EquationBox>,
        /** Horizontal offset of each child relative to the row's left edge. */
        val offsets: List<Float>,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox

    /** numerator / denominator separated by a horizontal bar. */
    data class Fraction(
        val numerator: EquationBox,
        /** Top offset of [numerator] relative to this box. */
        val numeratorTop: Float,
        /** Horizontal centering offset of [numerator]. */
        val numeratorX: Float,
        val denominator: EquationBox,
        val denominatorTop: Float,
        val denominatorX: Float,
        val barTop: Float,
        val barThickness: Float,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox

    /** Radical: optional small degree, √ sign and overbar (vinculum). */
    data class Radical(
        val degree: EquationBox?,
        val degreeX: Float,
        val degreeTop: Float,
        /** The √ glyph rendered as a tall text leaf. */
        val sign: Leaf,
        val signX: Float,
        val signTop: Float,
        val radicand: EquationBox,
        val radicandX: Float,
        val radicandTop: Float,
        /** Top offset of the vinculum rule. */
        val vinculumTop: Float,
        val vinculumThickness: Float,
        val vinculumX: Float,
        val vinculumWidth: Float,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox

    /** base with optional sub/superscripts placed to its right. */
    data class Script(
        val base: EquationBox,
        val sub: EquationBox?,
        val sup: EquationBox?,
        /** Left offset where scripts begin (right edge of base + gap). */
        val scriptX: Float,
        /** Top offsets of sub/sup relative to this box. */
        val subTop: Float,
        val supTop: Float,
        val scriptGap: Float,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox

    /** N-ary operator (∑/∫/∏) with limits and a body. */
    data class Nary(
        /** Operator glyph ("∑", "∫", "∏"). */
        val opGlyph: String,
        val op: Leaf,
        val opX: Float,
        val opTop: Float,
        val lower: EquationBox?,
        val lowerX: Float,
        val lowerTop: Float,
        val upper: EquationBox?,
        val upperX: Float,
        val upperTop: Float,
        val body: EquationBox?,
        val bodyX: Float,
        val bodyTop: Float,
        val gap: Float,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox

    /** Grid of cells with bracket glyphs; cells carry grid offsets. */
    data class Matrix(
        val cells: List<List<EquationBox>>,
        /** (x, y) top-left offset of each cell relative to this box. */
        val cellOffsets: List<List<Pair<Float, Float>>>,
        val openBracket: Leaf,
        val closeBracket: Leaf,
        val openX: Float,
        val closeX: Float,
        val bracketTop: Float,
        val bracketHeight: Float,
        override val width: Float,
        override val height: Float,
        override val baseline: Float
    ) : EquationBox
}
