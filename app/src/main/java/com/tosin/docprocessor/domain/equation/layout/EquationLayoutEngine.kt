package com.tosin.docprocessor.domain.equation.layout

import com.tosin.docprocessor.domain.equation.EquationContentDefaults
import com.tosin.docprocessor.domain.equation.LinearEquationParser
import com.tosin.docprocessor.domain.equation.MathNode

/**
 * Pure, deterministic math layout engine (WF-P2/P4).
 *
 * Consumes the [MathNode] AST produced by [LinearEquationParser] and computes
 * an [EquationBox] tree with widths, heights and baseline offsets in **points**.
 * No Android/Compose types; platform text measurement is injected through
 * [MathMeasurer] so JVM tests can use a deterministic fake.
 *
 * Supported constructs mirror the AST: text runs, rows, groups, fractions,
 * radicals, scripts (sub/sup), n-ary operators (sum/integral/product) and
 * matrices. Anything unparseable degrades to a plain text box — never throws.
 */
object EquationLayoutEngine {

    /** Vertical metrics derived from font size (ascent ≈ 0.8em, descent ≈ 0.2em). */
    private fun textHeight(fontSize: Float): Float = fontSize
    private fun textBaseline(fontSize: Float): Float = fontSize * 0.8f

    /** Lays out a single text run at [fontSize] using [measurer]. */
    fun leaf(text: String, fontSize: Float, measurer: MathMeasurer): EquationBox.Leaf {
        val safe = text.ifEmpty { " " }
        val width = measurer.measureWidthPt(safe, fontSize).coerceAtLeast(fontSize * 0.2f)
        val height = textHeight(fontSize).coerceAtLeast(1f)
        return EquationBox.Leaf(safe, fontSize, width, height, textBaseline(fontSize))
    }

    /**
     * Lays out [node] (or a text fallback when null) at [style]. Returns the
     * root box; never throws for malformed input.
     */
    fun layout(
        node: MathNode?,
        linearFallback: String?,
        style: EquationStyle = EquationStyle(),
        measurer: MathMeasurer = HeuristicMathMeasurer
    ): EquationBox {
        val root = node
            ?: MathNode.Text(EquationContentDefaults.preferredDisplay(linearFallback, null, null))
        return layoutNode(root, style, measurer, depth = 0)
    }

    /** Convenience: parse [linear] then lay out. */
    fun layoutLinear(
        linear: String?,
        style: EquationStyle = EquationStyle(),
        measurer: MathMeasurer = HeuristicMathMeasurer
    ): EquationBox = layout(LinearEquationParser.parse(linear), linear, style, measurer)

    /**
     * Estimates the intrinsic size (pt) of an equation laid out at [style].
     * Used by pagination/frame sizing (WF-P2). Never throws.
     */
    fun intrinsicSizePt(linear: String?, style: EquationStyle = EquationStyle()): Pair<Float, Float> {
        val box = layoutLinear(linear, style, HeuristicMathMeasurer)
        return box.width to box.height
    }

    private const val MAX_DEPTH = 64

    private fun layoutNode(node: MathNode, style: EquationStyle, measurer: MathMeasurer, depth: Int): EquationBox {
        if (depth > MAX_DEPTH) return leaf("…", style.fontSizePt, measurer)
        val fs = style.fontSizePt
        return when (node) {
            is MathNode.Text -> leaf(node.value, fs, measurer)

            is MathNode.Row -> {
                if (node.children.isEmpty()) leaf("", fs, measurer)
                else row(node.children.map { layoutNode(it, style, measurer, depth + 1) })
            }

            is MathNode.Group -> layoutNode(node.child, style, measurer, depth + 1)

            is MathNode.Fraction -> {
                val childStyle = style.copy(fontSizePt = fs * style.fractionScale)
                val num = layoutNode(node.numerator, childStyle, measurer, depth + 1)
                val den = layoutNode(node.denominator, childStyle, measurer, depth + 1)
                fraction(num, den, style)
            }

            is MathNode.Radical -> {
                val radicand = layoutNode(node.radicand, style, measurer, depth + 1)
                val degree = node.degree?.let {
                    layoutNode(it, style.copy(fontSizePt = fs * style.scriptScale), measurer, depth + 1)
                }
                radical(degree, radicand, style, measurer)
            }

            is MathNode.Script -> {
                val base = layoutNode(node.base, style, measurer, depth + 1)
                val scriptStyle = style.copy(fontSizePt = fs * style.scriptScale)
                val sub = node.sub?.let { layoutNode(it, scriptStyle, measurer, depth + 1) }
                val sup = node.sup?.let { layoutNode(it, scriptStyle, measurer, depth + 1) }
                script(base, sub, sup, style)
            }

            is MathNode.Nary -> {
                val limitStyle = style.copy(fontSizePt = fs * style.naryLimitScale)
                val lower = node.lower?.let { layoutNode(it, limitStyle, measurer, depth + 1) }
                val upper = node.upper?.let { layoutNode(it, limitStyle, measurer, depth + 1) }
                val body = node.body?.let { layoutNode(it, style, measurer, depth + 1) }
                nary(node.op, lower, upper, body, style, measurer)
            }

            is MathNode.Matrix -> matrix(node.rows, style, measurer, depth)
        }
    }

    // --- Box constructors -------------------------------------------------

    private fun row(children: List<EquationBox>): EquationBox {
        val offsets = mutableListOf<Float>()
        var x = 0f
        for (c in children) {
            offsets += x
            x += c.width
        }
        val width = x
        // Shared baseline: ascent = tallest baseline, descent = deepest bottom.
        val ascent = children.maxOf { it.baseline }
        val descent = children.maxOf { it.height - it.baseline }
        val height = (ascent + descent).coerceAtLeast(1f)
        return EquationBox.Row(children, offsets, width, height, ascent)
    }

    private fun fraction(num: EquationBox, den: EquationBox, style: EquationStyle): EquationBox {
        val fs = style.fontSizePt
        val bar = maxOf(style.fractionBarMinPt, fs * 0.04f)
        val pad = fs * 0.15f
        val width = maxOf(num.width, den.width) + fs * 0.2f
        val numX = (width - num.width) / 2f
        val numTop = 0f
        val barTop = numTop + num.baseline + pad
        val barBottom = barTop + bar
        val denTop = barBottom + pad
        val denX = (width - den.width) / 2f
        val height = denTop + den.height + pad * 0.5f
        val baseline = barTop + bar / 2f
        return EquationBox.Fraction(
            numerator = num, numeratorTop = numTop, numeratorX = numX,
            denominator = den, denominatorTop = denTop, denominatorX = denX,
            barTop = barTop, barThickness = bar,
            width = width, height = height, baseline = baseline
        )
    }

    private fun radical(
        degree: EquationBox?,
        radicand: EquationBox,
        style: EquationStyle,
        measurer: MathMeasurer
    ): EquationBox {
        val fs = style.fontSizePt
        val signFont = maxOf(fs * 1.1f, radicand.height * 1.1f)
        val sign = leaf("√", signFont, measurer)
        val vinculum = maxOf(0.8f, fs * 0.05f)
        val pad = fs * 0.1f
        val degreeGap = fs * 0.1f
        val signX = (degree?.width ?: 0f) + degreeGap
        val radicandX = signX + sign.width * 0.55f
        val vinculumX = radicandX - pad * 0.4f
        val width = radicandX + radicand.width + pad
        val radicandTop = vinculum + pad * 0.6f
        val baseline = radicandTop + radicand.baseline
        // Sign baseline aligns with the radicand baseline.
        val signTopValue = radicandTop + radicand.baseline - sign.baseline
        // Degree sits just above the sign's top, left-aligned.
        val degreeTop = (signTopValue - degreeGap - (degree?.height ?: 0f)).coerceAtLeast(0f)
        val height = maxOf(
            radicandTop + radicand.height + pad * 0.4f,
            degreeTop + (degree?.height ?: 0f) + pad * 0.4f
        )
        val vincWidth = width - vinculumX
        return EquationBox.Radical(
            degree = degree, degreeX = 0f, degreeTop = degreeTop,
            sign = sign, signX = signX, signTop = signTopValue,
            radicand = radicand, radicandX = radicandX, radicandTop = radicandTop,
            vinculumTop = 0f, vinculumThickness = vinculum,
            vinculumX = vinculumX, vinculumWidth = vincWidth,
            width = width, height = height.coerceAtLeast(1f), baseline = baseline
        )
    }

    private fun script(base: EquationBox, sub: EquationBox?, sup: EquationBox?, style: EquationStyle): EquationBox {
        if (sub == null && sup == null) return base
        val fs = style.fontSizePt
        val gap = fs * 0.06f
        val scriptX = base.width + gap
        // sup bottom sits [gap] above the base top; sub top sits [gap] below the base baseline.
        val supTopAbs = -gap - (sup?.height ?: 0f)          // relative to base top (0)
        val subTopAbs = base.baseline + gap                  // relative to base top
        val minTop = minOf(0f, supTopAbs)
        val maxBottom = maxOf(base.height, subTopAbs + (sub?.height ?: 0f))
        val height = (maxBottom - minTop).coerceAtLeast(base.height)
        val width = scriptX + maxOf(sup?.width ?: 0f, sub?.width ?: 0f)
        val baseline = base.baseline - minTop
        return EquationBox.Script(
            base = base, sub = sub, sup = sup,
            scriptX = scriptX,
            subTop = subTopAbs - minTop,
            supTop = supTopAbs - minTop,
            scriptGap = gap,
            width = width, height = height, baseline = baseline.coerceIn(0f, height)
        )
    }

    private fun nary(
        op: MathNode.NaryOp,
        lower: EquationBox?,
        upper: EquationBox?,
        body: EquationBox?,
        style: EquationStyle,
        measurer: MathMeasurer
    ): EquationBox {
        val fs = style.fontSizePt
        val glyph = when (op) {
            MathNode.NaryOp.SUM -> "∑"
            MathNode.NaryOp.INTEGRAL -> "∫"
            MathNode.NaryOp.PRODUCT -> "∏"
        }
        val opLeaf = leaf(glyph, fs * 1.4f, measurer)
        val gap = fs * 0.15f
        val upperH = upper?.height ?: 0f
        val lowerH = lower?.height ?: 0f
        val opTop = upperH + gap
        val bodyBox = body ?: leaf("", fs, measurer)
        val width = opLeaf.width + gap + bodyBox.width
        val height = maxOf(opTop + opLeaf.height + gap + lowerH, bodyBox.height)
        // baseline: op baseline when limits present, else aligned with body
        val opBaseline = opTop + opLeaf.baseline
        val baseline = maxOf(opBaseline, bodyBox.baseline)
        val bodyTop = (baseline - bodyBox.baseline).coerceAtLeast(0f)
        return EquationBox.Nary(
            opGlyph = glyph, op = opLeaf,
            opX = 0f, opTop = opTop,
            lower = lower, lowerX = (opLeaf.width - (lower?.width ?: 0f)) / 2f,
            lowerTop = opTop + opLeaf.height + gap,
            upper = upper, upperX = (opLeaf.width - (upper?.width ?: 0f)) / 2f, upperTop = 0f,
            body = bodyBox, bodyX = opLeaf.width + gap, bodyTop = bodyTop,
            gap = gap,
            width = width, height = height.coerceAtLeast(1f), baseline = baseline
        )
    }

    private fun matrix(
        rows: List<List<MathNode>>,
        style: EquationStyle,
        measurer: MathMeasurer,
        depth: Int
    ): EquationBox {
        if (rows.isEmpty()) return leaf("[]", style.fontSizePt, measurer)
        val pad = style.matrixPaddingPt
        val laidRows = rows.map { row -> row.map { layoutNode(it, style, measurer, depth + 1) } }
        val cols = laidRows.maxOf { it.size }.coerceAtLeast(1)
        val empty = leaf("", style.fontSizePt, measurer)
        val normalized = laidRows.map { row -> row + List((cols - row.size).coerceAtLeast(0)) { empty } }
        val colWidths = (0 until cols).map { c -> normalized.maxOf { it[c].width } + pad * 2 }
        val rowHeights = normalized.map { row -> row.maxOf { it.height } + pad * 2 }
        val bracketFont = style.fontSizePt * 1.3f
        val openBracket = leaf("(", bracketFont, measurer)
        val closeBracket = leaf(")", bracketFont, measurer)
        val bracketW = openBracket.width
        val innerW = colWidths.sum()
        val innerH = rowHeights.sum()
        val width = bracketW + innerW + bracketW
        val height = innerH.coerceAtLeast(bracketFont)
        val baseline = height / 2f
        // Cell (x, y) top-left offsets: x accumulates per column, y per row.
        val offsets = normalized.mapIndexed { r, row ->
            row.mapIndexed { c, _ ->
                (bracketW + colWidths.subList(0, c).sum()) to rowHeights.subList(0, r).sum()
            }
        }
        return EquationBox.Matrix(
            cells = normalized,
            cellOffsets = offsets,
            openBracket = openBracket, closeBracket = closeBracket,
            openX = 0f, closeX = width - bracketW,
            bracketTop = (height - bracketFont) / 2f, bracketHeight = bracketFont,
            width = width, height = height, baseline = baseline
        )
    }
}
