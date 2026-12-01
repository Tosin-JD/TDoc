package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/** Emits every `InlineNode` variant as ODF text markup. */
internal class OdtInlineSerializer(
    private val context: OdtSerializationContext,
    private val graphic: OdtGraphicSerializer,
    private val support: OdtXmlSupport
) {

    fun inline(
        node: InlineNode,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan,
        style: TextStyle = TextStyle()
    ): String = when (node) {
        is InlineNode.Text -> {
            val merged = style.mergedWith(node.style)
            val value = support.text(node.text)
            val styleName =
                if (merged == TextStyle()) null else context.textStyleName(merged)
            val styleAttribute = styleName?.let { """ text:style-name="$it"""" }.orEmpty()
            """<text:span$styleAttribute xml:space="preserve">$value</text:span>"""
        }

        is InlineNode.Span -> node.children.joinToString("") {
            inline(it, emitter, imagePaths, plan, style.mergedWith(node.style))
        }

        is InlineNode.Break -> when (node.kind) {
            BreakKind.COLUMN -> "<text:column-break/>"
            BreakKind.PAGE -> "<text:page-break/>"
            else -> "<text:line-break/>"
        }

        // WF-H14: formulas render their cached result; the expression is
        // emitted as table:formula on the owning cell (see tableRow).
        is InlineNode.Formula -> """<text:span xml:space="preserve">${support.text(node.result)}</text:span>"""

        is InlineNode.Tab -> "<text:tab/>"
        is InlineNode.NoBreakHyphen -> "&#x2011;"
        is InlineNode.SoftHyphen -> "&#x00AD;"
        is InlineNode.Symbol -> support.text(node.characterCode.orEmpty())
        is InlineNode.Hyperlink -> """<text:a${
            node.target?.let { """ xlink:href="${support.attr(it)}"""" }.orEmpty()
        }>${node.children.joinToString("") { inline(it, emitter, imagePaths, plan, style) }}</text:a>"""

        is InlineNode.Drawing -> graphic.image(node.resourceId, node.altText, imagePaths, node.frameStyle)
        is InlineNode.Field -> node.result.joinToString("") { inline(it, emitter, imagePaths, plan, style) }
        // WF-L12: ODF reference element keeps the target name.
        is InlineNode.CrossReference -> """<text:reference-ref text:reference-format="${
            if (node.includesPageNumber && node.text == null) "page" else "text"
        }" text:ref-name="${support.attr(node.targetAnchor)}">${
            support.text(node.text ?: node.targetAnchor)
        }</text:reference-ref>"""
        // WF-L16: citation keeps its display text; bibliography marks are best-effort.
        is InlineNode.Citation -> """<text:span xml:space="preserve">${support.text(node.text ?: node.sourceKey)}</text:span>"""
        // WF-L17: merge placeholder round-trips as a labelled field element.
        is InlineNode.MailMergeField -> """<text:mergefield text:label="${
            support.attr(node.fieldName)
        }" text:placeholder-type="text">${support.text(node.displayText ?: node.fieldName)}</text:mergefield>"""
        // WF-L13/L14: real ODF note with citation and body.
        is InlineNode.NoteReference -> {
            val body = context.noteBodies[node.referenceId] as? BlockNode.NoteBody
            val label = context.noteNumbers[node.kind to node.referenceId] ?: ""
            val noteClass = if (node.kind == NoteKind.ENDNOTE) "endnote" else "footnote"
            val bodyXml = body?.let {
                emitter.emit(it.blocks, imagePaths, plan)
            } ?: ""
            """<text:note text:id="${support.attr(node.referenceId)}" text:note-class="$noteClass">""" +
                    """<text:note-citation text:label="$label"/>""" +
                    """<text:note-body>$bodyXml</text:note-body></text:note>"""
        }

        is InlineNode.Revision -> node.children.joinToString("") { inline(it, emitter, imagePaths, plan, style) }
        is InlineNode.ContentControl -> node.children.joinToString("") { inline(it, emitter, imagePaths, plan, style) }
        is InlineNode.Ruby -> node.base.joinToString("") { inline(it, emitter, imagePaths, plan, style) }
        is InlineNode.TextBox -> graphic.shapeFrame(node.frameStyle, emitter.emit(node.blocks, imagePaths, plan))
        is InlineNode.Shape -> graphic.shapeFrame(node.frameStyle, support.text(node.text.orEmpty()), node.shapeType.odfElement())
        is InlineNode.Chart -> "<text:p>${
            support.text(
                listOfNotNull(
                    node.title,
                    "(${node.chartType.name})"
                ).joinToString(" ")
            )
        }</text:p>"

        is InlineNode.SmartArt -> "<text:p>${
            support.text(node.nodes.joinToString(" → ") { it.text }.ifBlank { "SmartArt" })
        }</text:p>"

        is InlineNode.BookmarkBoundary, is InlineNode.CommentBoundary,
        is InlineNode.CommentReference -> ""

        is InlineNode.Opaque -> throw IllegalArgumentException("Cannot export opaque inline content ${node.node.localName}: ${node.node.reason.orEmpty()}")
    }
}
