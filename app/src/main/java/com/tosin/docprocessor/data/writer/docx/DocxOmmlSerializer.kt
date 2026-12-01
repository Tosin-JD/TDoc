package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.equation.LinearEquationParser
import com.tosin.docprocessor.domain.equation.MathNode
import com.tosin.docprocessor.domain.equation.layout.EquationLayoutEngine
import kotlin.math.roundToInt

/**
 * Generates OMML (Office Math) XML for the DOCX construct subset covered by
 * WF-P4/P7: text runs, fractions, radicals, scripts, n-ary operators and
 * matrices. Input is the equation's linear form (parsed to [MathNode]) —
 * unparseable input degrades to a plain `m:r`/`m:t` run so content is never
 * lost. Output is a complete `<m:oMath>` element including `xmlns:m`.
 */
object DocxOmmlSerializer {

    private const val M = "http://schemas.openxmlformats.org/officeDocument/2006/math"

    /** Serializes [linear] (or a pre-parsed [ast]) to an `<m:oMath>` fragment. */
    fun toOmml(linear: String?, ast: MathNode? = null): String {
        val node = ast ?: LinearEquationParser.parse(linear)
        val body = if (node != null) emitNode(node) else escapeXml(linear.orEmpty())
        return """<m:oMath xmlns:m="$M">$body</m:oMath>"""
    }

    private fun emitNode(node: MathNode): String = when (node) {
        is MathNode.Text -> run(node.value)
        is MathNode.Row -> node.children.joinToString("") { emitNode(it) }
        is MathNode.Group -> "<m:d><m:dPr><m:begChr m:val=\"(\"/><m:endChr m:val=\")\"/></m:dPr>${emitNode(node.child)}</m:d>"
        is MathNode.Fraction ->
            "<m:f><m:num>${emitNode(node.numerator)}</m:num><m:den>${emitNode(node.denominator)}</m:den></m:f>"

        is MathNode.Radical -> {
            val deg = node.degree?.let { "<m:deg>${emitNode(it)}</m:deg>" }.orEmpty()
            "<m:rad>$deg<m:e>${emitNode(node.radicand)}</m:e></m:rad>"
        }

        is MathNode.Script -> {
            val base = "<m:e>${emitNode(node.base)}</m:e>"
            val sub = node.sub?.let { "<m:sub>${emitNode(it)}</m:sub>" }.orEmpty()
            val sup = node.sup?.let { "<m:sup>${emitNode(it)}</m:sup>" }.orEmpty()
            when {
                sub.isNotEmpty() && sup.isNotEmpty() -> "<m:sSubSup>$base$sub$sup</m:sSubSup>"
                sub.isNotEmpty() -> "<m:sSub>$base$sub</m:sSub>"
                sup.isNotEmpty() -> "<m:sSup>$base$sup</m:sSup>"
                else -> base
            }
        }

        is MathNode.Nary -> {
            val chr = when (node.op) {
                MathNode.NaryOp.SUM -> "∑"
                MathNode.NaryOp.INTEGRAL -> "∫"
                MathNode.NaryOp.PRODUCT -> "∏"
            }
            val sub = node.lower?.let { "<m:sub>${emitNode(it)}</m:sub>" }.orEmpty()
            val sup = node.upper?.let { "<m:sup>${emitNode(it)}</m:sup>" }.orEmpty()
            val body = node.body?.let { "<m:e>${emitNode(it)}</m:e>" } ?: "<m:e/>"
            """<m:nary><m:naryPr><m:chr m:val="$chr"/><m:subHide m:val="0"/><m:supHide m:val="0"/></m:naryPr>$sub$sup$body</m:nary>"""
        }

        is MathNode.Matrix -> {
            val rows = node.rows.joinToString("") { row ->
                "<m:mr>${row.joinToString("") { "<m:e>${emitNode(it)}</m:e>" }}</m:mr>"
            }
            "<m:m><m:mPr><m:baseJc m:val=\"center\"/><m:plcHide m:val=\"1\"/><m:rSpRule m:val=\"single\"/></m:mPr>$rows</m:m>"
        }
    }

    private fun run(text: String): String =
        "<m:r><m:t xml:space=\"preserve\">${escapeXml(text)}</m:t></m:r>"

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }
}
