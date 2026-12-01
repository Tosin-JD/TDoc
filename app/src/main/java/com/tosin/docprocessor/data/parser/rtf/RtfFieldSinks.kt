package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.FieldInstructionParser
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import java.nio.charset.Charset

/** `\fldinst` instruction text inside a `\field` destination. */
internal class InstructionSink(
    private val parent: FieldSink
) : RtfSink {
    private val buf = StringBuilder()

    override fun text(str: String, props: RtfCharProps) {
        buf.append(str)
    }

    override fun byte(value: Int, props: RtfCharProps) {
        buf.append(value.toChar())
    }

    override fun symbol(char: String, props: RtfCharProps) {
        buf.append(char)
    }

    override fun controlWord(name: String, arg: Int?): Boolean = true

    fun commit() {
        parent.instruction.append(buf)
        buf.setLength(0)
    }
}

/** `\fldrslt` result content inside a `\field` destination. */
internal class InlineCollector(
    private val resolverProvider: () -> RtfStyleResolver,
    private val charsetProvider: () -> Charset
) : RtfSink {
    private val acc = ParaAcc()
    val inlines: List<InlineNode> get() = acc.nodes(resolverProvider())

    override fun text(str: String, props: RtfCharProps) {
        acc.text(str, props, resolverProvider())
    }

    override fun byte(value: Int, props: RtfCharProps) {
        text(RtfTextDecoder.decodeSingleByte(value, charsetProvider()), props)
    }

    override fun symbol(char: String, props: RtfCharProps) {
        when (char) {
            "~", " " -> text("\u00A0", props)
            "-" -> acc.inline(InlineNode.SoftHyphen(), resolverProvider())
            "_" -> acc.inline(InlineNode.NoBreakHyphen(), resolverProvider())
            "|" -> Unit
            else -> text(char, props)
        }
    }

    override fun inline(node: InlineNode) {
        acc.inline(node, resolverProvider())
    }

    override fun endParagraph(props: RtfParaProps) {
        lineBreak()
    }

    override fun lineBreak() {
        acc.inline(InlineNode.Break(BreakKind.LINE), resolverProvider())
    }

    override fun tab() {
        acc.inline(InlineNode.Tab(), resolverProvider())
    }
}

/** `\field` destination: collects instruction + result, emits on pop. */
internal class FieldSink(
    private val outer: RtfSink?
) : RtfSink {
    val instruction = StringBuilder()
    val result = mutableListOf<InlineNode>()
    var resultSeen = false

    override fun inline(node: InlineNode) {
        result += node
    }

    override fun inlines(nodes: List<InlineNode>) {
        result += nodes
    }

    fun emit() {
        val instr = instruction.toString().trim()
        when {
            instr.isEmpty() -> result.forEach { outer?.inline(it) }
            instr.startsWith("HYPERLINK", ignoreCase = true) -> {
                val (target, anchor) = parseHyperlink(instr)
                outer?.inline(
                    InlineNode.Hyperlink(
                        children = result.toList(),
                        target = target,
                        anchorName = anchor
                    )
                )
            }

            else -> {
                val parsed = FieldInstructionParser.parse(instr)
                outer?.inline(
                    InlineNode.Field(
                        kind = parsed.kind?.ifBlank { null } ?: instr.substringBefore(' ').ifBlank { null },
                        instruction = instr,
                        result = result.toList(),
                        isSimple = !resultSeen,
                        arguments = parsed.arguments,
                        locked = FieldInstructionParser.isLocked(instr)
                    )
                )
            }
        }
    }

    private fun parseHyperlink(instr: String): Pair<String?, String?> {
        // Forms: HYPERLINK "url" \o "tip" | HYPERLINK \l "anchor"
        val rest = instr.removePrefix("HYPERLINK").trimStart()
        val isLocal = rest.startsWith("\\l", ignoreCase = true) ||
                rest.startsWith("\\l ", ignoreCase = true)
        val quoted = Regex("\"([^\"]*)\"").find(rest)?.groupValues?.get(1)
        return if (isLocal) null to quoted else quoted to null
    }
}
