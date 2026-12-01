package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.data.parser.common.rAttr
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.domain.document.FieldInstructionParser
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionDetails
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element

/** Parses mixed inline content (runs, hyperlinks, fields, revisions, SDTs). */
internal class DocxInlineContainerParser(
    private val context: DocxMapContext,
    private val runMapper: DocxRunMapper
) {

    /** Mutable state for one open `w:fldChar begin` … `end` pair (R-02). */
    private class FieldFrame {
        val instruction = StringBuilder()
        val result = mutableListOf<InlineNode>()
        var inResult = false
        var locked = false

        fun toField(anchor: SourceAnchor): InlineNode.Field {
            val instr = instruction.toString()
            val parsed = FieldInstructionParser.parse(instr)
            return InlineNode.Field(
                kind = parsed.kind,
                instruction = instr.trim(),
                result = result.toList(),
                isSimple = false,
                arguments = parsed.arguments,
                locked = locked,
                anchor = anchor
            )
        }
    }

    /** Parses mixed inline content inside a paragraph-like container. */
    fun parseInlineContainer(container: Element, baseRunStyle: TextStyle): List<InlineNode> {
        val inlines = mutableListOf<InlineNode>()
        // R-02: a stack of open field frames so nested begin/end pairs work and
        // an unclosed begin degrades to a field node instead of swallowing the
        // rest of the paragraph.
        val fieldStack = ArrayDeque<FieldFrame>()

        fun emitField(frame: FieldFrame) {
            val field = frame.toField(SourceAnchor(context.part, "w:fldChar"))
            val parent = fieldStack.lastOrNull()
            if (parent != null) {
                parent.result += field
            } else {
                inlines += field
            }
        }

        val children = container.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            when {
                child.matchesNs(Ns.W, "r") -> {
                    val rc = runMapper.parseRun(child, baseRunStyle)
                    when (rc.fieldChar) {
                        "begin" -> fieldStack.addLast(FieldFrame())
                        "locked" -> fieldStack.lastOrNull()?.let { it.locked = true }
                        "separate" -> fieldStack.lastOrNull()?.let { it.inResult = true }
                    }
                    val current = fieldStack.lastOrNull()
                    if (rc.instructionText.isNotEmpty() && current != null) {
                        current.instruction.append(rc.instructionText)
                    }
                    if (rc.nodes.isNotEmpty()) {
                        if (current == null) {
                            inlines.addAll(rc.nodes)
                        } else {
                            current.result.addAll(rc.nodes)
                        }
                    }
                    if (rc.fieldChar == "end") {
                        fieldStack.removeLastOrNull()?.let(::emitField)
                    }
                }

                child.matchesNs(Ns.W, "hyperlink") -> inlines += parseHyperlink(child, baseRunStyle)
                child.matchesNs(Ns.W, "bookmarkStart") -> inlines += InlineNode.BookmarkBoundary(
                    bookmarkId = child.wAttr("id").orEmpty(),
                    name = child.wAttr("name"),
                    isStart = true,
                    anchor = SourceAnchor(context.part, "w:bookmarkStart", nativeId = child.wAttr("id"))
                )

                child.matchesNs(Ns.W, "bookmarkEnd") -> inlines += InlineNode.BookmarkBoundary(
                    bookmarkId = child.wAttr("id").orEmpty(),
                    isStart = false,
                    anchor = SourceAnchor(context.part, "w:bookmarkEnd", nativeId = child.wAttr("id"))
                )

                child.matchesNs(Ns.W, "commentRangeStart") -> inlines += InlineNode.CommentBoundary(
                    commentId = child.wAttr("id").orEmpty(),
                    isStart = true,
                    anchor = SourceAnchor(context.part, "w:commentRangeStart", nativeId = child.wAttr("id"))
                )

                child.matchesNs(Ns.W, "commentRangeEnd") -> inlines += InlineNode.CommentBoundary(
                    commentId = child.wAttr("id").orEmpty(),
                    isStart = false,
                    anchor = SourceAnchor(context.part, "w:commentRangeEnd", nativeId = child.wAttr("id"))
                )

                child.matchesNs(Ns.W, "fldSimple") -> inlines += parseSimpleField(child, baseRunStyle)
                child.matchesNs(Ns.W, "ins") -> inlines += revisionNode(
                    RevisionKind.INSERTION,
                    child,
                    baseRunStyle,
                    "w:ins"
                )

                child.matchesNs(Ns.W, "del") -> inlines += revisionNode(
                    RevisionKind.DELETION,
                    child,
                    baseRunStyle,
                    "w:del"
                )

                child.matchesNs(Ns.W, "moveFrom") -> inlines += revisionNode(
                    RevisionKind.MOVE_FROM,
                    child,
                    baseRunStyle,
                    "w:moveFrom"
                )

                child.matchesNs(Ns.W, "moveTo") -> inlines += revisionNode(
                    RevisionKind.MOVE_TO,
                    child,
                    baseRunStyle,
                    "w:moveTo"
                )

                child.matchesNs(Ns.W, "sdt") -> inlines += parseSdt(child, baseRunStyle)
                child.matchesNs(Ns.W, "smartTag") || child.matchesNs(Ns.W, "customXml") ->
                    inlines += parseInlineContainer(child, baseRunStyle)

                child.matchesNs(Ns.W, "proofErr") -> Unit
                child.matchesNs(Ns.M, "oMath") || child.matchesNs(Ns.M, "oMathPara") -> inlines += parseMath(child)
                else -> Unit
            }
        }
        // R-02: flush unclosed fields innermost-first so the paragraph tail is
        // not swallowed; each frame degrades to a Field with whatever it has.
        while (fieldStack.isNotEmpty()) {
            emitField(fieldStack.removeLast())
        }
        return inlines
    }

    private fun parseHyperlink(child: Element, baseRunStyle: TextStyle): InlineNode.Hyperlink {
        val relId = child.rAttr("id")
        val relationship = relId?.takeIf { it.isNotBlank() }?.let { context.relationships()[it] }
        return InlineNode.Hyperlink(
            children = parseInlineContainer(child, baseRunStyle),
            target = relationship?.target?.takeIf { relationship.isExternal },
            anchorName = child.wAttr("anchor")?.takeIf { it.isNotBlank() },
            tooltip = child.wAttr("tooltip")?.takeIf { it.isNotBlank() },
            docLocation = child.wAttr("docLocation")?.takeIf { it.isNotBlank() },
            anchor = SourceAnchor(context.part, "w:hyperlink", relationshipId = relId)
        )
    }

    private fun parseSimpleField(child: Element, baseRunStyle: TextStyle): InlineNode.Field {
        val instr = child.wAttr("instr").orEmpty()
        val parsed = FieldInstructionParser.parse(instr)
        return InlineNode.Field(
            kind = parsed.kind,
            instruction = instr.trim(),
            result = parseInlineContainer(child, baseRunStyle),
            isSimple = true,
            arguments = parsed.arguments,
            anchor = SourceAnchor(context.part, "w:fldSimple")
        )
    }

    private fun parseSdt(sdt: Element, baseRunStyle: TextStyle): InlineNode {
        val sdtPr = sdt.wFirst("sdtPr")
        val content = sdt.wFirst("sdtContent")
        return InlineNode.ContentControl(
            tag = sdtPr?.wFirst("tag")?.wAttr("val"),
            alias = sdtPr?.wFirst("alias")?.wAttr("val"),
            binding = sdtPr?.wFirst("dataBinding")?.wAttr("xpath")?.takeIf { it.isNotBlank() },
            children = content?.let { parseInlineContainer(it, baseRunStyle) }.orEmpty(),
            anchor = SourceAnchor(context.part, "w:sdt")
        )
    }

    private fun parseMath(child: Element): List<InlineNode> {
        val inlines = mutableListOf<InlineNode>()
        inlines += InlineNode.Opaque(
            com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture.capture(
                child,
                SourceAnchor(context.part, "m:oMath"),
                "equation preserved as OMML"
            )
        )
        // Readable linear projection so the equation is visible
        // in the document flow, not just preserved opaquely.
        val linear = child.descendantsNs(Ns.M, "t")
            .joinToString("") { it.textContent }
        if (linear.isNotBlank()) {
            inlines += InlineNode.Text(linear, TextStyle(), SourceAnchor(context.part, "m:oMath"))
        }
        return inlines
    }

    /** Builds an [InlineNode.Revision] with full provenance (WF-M1). */
    private fun revisionNode(
        kind: RevisionKind,
        element: Element,
        baseRunStyle: TextStyle,
        localName: String
    ): InlineNode.Revision {
        val author = element.wAttr("author")?.takeIf { it.isNotBlank() }
        val date = element.wAttr("date")?.takeIf { it.isNotBlank() }
        val changeId = element.wAttr("id")?.takeIf { it.isNotBlank() }
        return InlineNode.Revision(
            kind = kind,
            author = author,
            date = date,
            children = parseInlineContainer(element, baseRunStyle),
            details = RevisionDetails(
                changeId = changeId,
                rsid = element.wAttr("rsid")?.takeIf { it.isNotBlank() },
                kind = kind,
                author = author,
                date = date,
                movePairId = element.wAttr("id")
                    ?.takeIf { kind == RevisionKind.MOVE_FROM || kind == RevisionKind.MOVE_TO }
            ),
            anchor = SourceAnchor(context.part, localName, nativeId = changeId)
        )
    }
}
