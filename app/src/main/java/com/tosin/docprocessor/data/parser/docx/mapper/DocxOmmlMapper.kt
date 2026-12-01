package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.domain.equation.LinearEquationParser
import com.tosin.docprocessor.domain.equation.MathNode
import org.w3c.dom.Element
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

/**
 * Pure-Kotlin OMML (Office Math) reader for the DOCX construct subset covered
 * by WF-P4/P7: runs/text, fractions (`m:f`), radicals (`m:rad`), scripts
 * (`m:sSub`/`m:sSup`/`m:sSubSup`), n-ary operators (`m:nary`), matrices
 * (`m:m`) and delimiters (`m:d`). Anything unrecognized degrades to its text
 * projection — content is never dropped.
 *
 * The mapper works on DOM [Element]s (consistent with the other DOCX mappers)
 * and also accepts serialized OMML via [parseXml].
 */
object DocxOmmlMapper {

    private const val M = "http://schemas.openxmlformats.org/officeDocument/2006/math"

    data class Result(
        val ast: MathNode?,
        /** Canonical linear form derived from the AST. */
        val linear: String,
        /** True when the whole subtree was understood. */
        val fullyParsed: Boolean
    )

    /** Parses a serialized OMML fragment (e.g. captured `OpaqueNode.serializedXml`). */
    fun parseXml(xml: String): Result {
        if (xml.isBlank()) return Result(null, "", true)
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val root = doc.documentElement
            parseElement(root)
        }.getOrElse { Result(null, "", false) }
    }

    /** Parses an `m:oMath`/`m:oMathPara` DOM element. */
    fun parseElement(element: Element): Result {
        val sb = StringBuilder()
        val ast = parseContainer(element, sb)
        val linear = if (ast != null) LinearEquationParser.toLinear(ast) else sb.toString().trim()
        return Result(ast, linear, ast != null)
    }

    private fun local(el: Element): String = el.localName ?: el.nodeName.substringAfter(':', el.nodeName)
    private fun isM(el: Element, name: String): Boolean =
        local(el) == name && (el.namespaceURI == M || el.namespaceURI == null)

    private fun children(el: Element): List<Element> {
        val out = mutableListOf<Element>()
        val nodes = el.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n is Element) out += n
        }
        return out
    }

    private fun parseContainer(el: Element, sb: StringBuilder): MathNode? {
        val parts = mutableListOf<MathNode>()
        for (child in children(el)) {
            val node = parseNode(child, sb) ?: continue
            parts += node
        }
        return when (parts.size) {
            0 -> null
            1 -> parts[0]
            else -> MathNode.Row(parts)
        }
    }

    private fun parseNode(el: Element, sb: StringBuilder): MathNode? = when {
        isM(el, "oMath") || isM(el, "oMathPara") || isM(el, "num") || isM(el, "den") ||
                isM(el, "e") || isM(el, "sub") || isM(el, "sup") || isM(el, "deg") ->
            parseContainer(el, sb)

        isM(el, "r") -> {
            // math run: m:t text, plus m:rPr styling ignored
            val text = children(el).filter { isM(it, "t") }.joinToString("") { it.textContent }
            if (text.isNotEmpty()) {
                sb.append(text)
                MathNode.Text(text)
            } else null
        }

        isM(el, "f") -> {
            val num = children(el).firstOrNull { isM(it, "num") }?.let { parseContainer(it, sb) }
                ?: MathNode.Text("")
            val den = children(el).firstOrNull { isM(it, "den") }?.let { parseContainer(it, sb) }
                ?: MathNode.Text("")
            MathNode.Fraction(num, den)
        }

        isM(el, "rad") -> {
            val deg = children(el).firstOrNull { isM(it, "deg") }?.let { parseContainer(it, sb) }
            val e = children(el).firstOrNull { isM(it, "e") }?.let { parseContainer(it, sb) }
                ?: MathNode.Text("")
            MathNode.Radical(deg, e)
        }

        isM(el, "sSub") || isM(el, "sSup") || isM(el, "sSubSup") -> {
            fun arg(name: String) = children(el).firstOrNull { isM(it, name) }?.let { parseContainer(it, sb) }
            val base = arg("e") ?: MathNode.Text("")
            val sub = arg("sub")
            val sup = arg("sup")
            MathNode.Script(base, sub, sup)
        }

        isM(el, "nary") -> {
            val chr = children(el).firstOrNull { isM(it, "naryPr") }
                ?.let { pr -> descendantsText(pr, "chr") }
                ?.ifEmpty { null }
            val op = when (chr) {
                "∑", "\u2211" -> MathNode.NaryOp.SUM
                "∫", "\u222B" -> MathNode.NaryOp.INTEGRAL
                "∏", "\u220F" -> MathNode.NaryOp.PRODUCT
                else -> null
            }
            if (op == null) {
                // Unsupported n-ary: keep text projection
                parseContainer(el, sb)
            } else {
                val sub = children(el).firstOrNull { isM(it, "sub") }?.let { parseContainer(it, sb) }
                val sup = children(el).firstOrNull { isM(it, "sup") }?.let { parseContainer(it, sb) }
                val body = children(el).firstOrNull { isM(it, "e") }?.let { parseContainer(it, sb) }
                MathNode.Nary(op, sub, sup, body)
            }
        }

        isM(el, "m") -> {
            val rows = mutableListOf<List<MathNode>>()
            for (mr in children(el).filter { isM(it, "mr") }) {
                val cells = children(mr).filter { isM(it, "e") }
                    .map { parseContainer(it, sb) ?: MathNode.Text("") }
                rows += cells
            }
            if (rows.isEmpty()) null else MathNode.Matrix(rows)
        }

        isM(el, "d") -> {
            // delimiters ignored structurally; keep contents grouped
            val inner = children(el).filter {
                !isM(it, "dPr") && !isM(it, "begChr") && !isM(it, "endChr") && !isM(
                    it,
                    "sepChr"
                )
            }
            val node = inner.mapNotNull { parseNode(it, sb) }
            when (node.size) {
                0 -> null
                1 -> MathNode.Group(node[0])
                else -> MathNode.Group(MathNode.Row(node))
            }
        }

        isM(el, "func") -> {
            // Function name is the concatenated m:t under m:fName.
            val name = children(el).firstOrNull { isM(it, "fName") }
                ?.let { f -> textOf(f) }
                .orEmpty()
            val arg = children(el).firstOrNull { isM(it, "e") }?.let { parseContainer(it, sb) }
            if (name.isNotEmpty() && arg != null) {
                MathNode.Row(listOf(MathNode.Text(name), MathNode.Group(arg)))
            } else arg
        }

        isM(el, "acc") || isM(el, "bar") || isM(el, "groupChr") -> parseContainer(el, sb)

        else -> {
            // Unknown element: recurse to keep text content visible
            val text = el.textContent?.trim().orEmpty()
            if (text.isNotEmpty()) {
                sb.append(text)
                MathNode.Text(text)
            } else {
                parseContainer(el, sb)
            }
        }
    }

    private fun textOf(el: Element): String {
        val sb = StringBuilder()
        val nodes = el.getElementsByTagNameNS(M, "t")
        for (i in 0 until nodes.length) sb.append(nodes.item(i).textContent)
        if (sb.isEmpty()) {
            val nodes2 = el.getElementsByTagName("t")
            for (i in 0 until nodes2.length) sb.append(nodes2.item(i).textContent)
        }
        return sb.toString()
    }

    private fun descendantsText(el: Element, localName: String): String {
        val sb = StringBuilder()
        val nodes = el.getElementsByTagNameNS(M, localName)
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n is Element) sb.append(n.getAttribute("m:val").ifEmpty { n.getAttribute("val") })
        }
        if (sb.isEmpty()) {
            val nodes2 = el.getElementsByTagName(localName)
            for (i in 0 until nodes2.length) {
                val n = nodes2.item(i)
                if (n is Element) sb.append(n.getAttribute("m:val").ifEmpty { n.getAttribute("val") })
            }
        }
        return sb.toString()
    }
}
