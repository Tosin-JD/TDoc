package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.formatting.KerningPolicy
import com.tosin.docprocessor.domain.typography.FontSizePolicy

internal class DocxInlineSerializer(
    private val state: DocxSerializationState,
    private val graphics: DocxGraphicSerializer,
    private val emitBlock: (BlockNode, Map<String, String>, DocxNumberingPlan) -> String
) {

    fun inline(
        node: InlineNode,
        imageIds: Map<String, String>,
        plan: DocxNumberingPlan,
        style: TextStyle = TextStyle()
    ): String =
        when (node) {
            is InlineNode.Text -> run(node.text, style.mergedWith(node.style))
            // WF-H14: emit the cached result; the expression is not yet a
            // w:fldChar (formula authoring lands with the formula bar).
            is InlineNode.Formula -> run(node.result, style)
            is InlineNode.Span -> node.children.joinToString("") {
                inline(
                    it,
                    imageIds,
                    plan,
                    style.mergedWith(node.style)
                )
            }

            is InlineNode.Break -> when (node.kind) {
                BreakKind.PAGE -> "<w:r><w:br w:type=\"page\"/></w:r>"
                BreakKind.COLUMN -> "<w:r><w:br w:type=\"column\"/></w:r>"
                else -> "<w:r><w:br/></w:r>"
            }

            is InlineNode.Tab -> "<w:r><w:tab/></w:r>"
            is InlineNode.NoBreakHyphen -> run("\u2011", style)
            is InlineNode.SoftHyphen -> run("\u00AD", style)
            is InlineNode.Symbol -> node.characterCode?.let { run(it, style) }.orEmpty()
            is InlineNode.Hyperlink -> node.children.joinToString("") { inline(it, imageIds, plan, style) }
            is InlineNode.Revision, is InlineNode.ContentControl -> when (node) {
                is InlineNode.Revision -> node.children.joinToString("") { inline(it, imageIds, plan, style) }
                is InlineNode.ContentControl -> node.children.joinToString("") { inline(it, imageIds, plan, style) }
                else -> ""
            }

            is InlineNode.Field -> {
                // WF-K3/L1: real field markup when an instruction exists;
                // cached result text is the fldSimple body. Locked fields use
                // the complex fldChar form because fldSimple cannot express
                // `w:fldCharType="locked"` (WF-L5).
                val instruction = node.instruction.trim().ifEmpty { node.fieldCode }.trim()
                val body = node.result.joinToString("") { inline(it, imageIds, plan, style) }
                when {
                    instruction.isEmpty() -> body
                    node.locked -> {
                        "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>" +
                                "<w:r><w:fldChar w:fldCharType=\"locked\"/></w:r>" +
                                "<w:r><w:instrText xml:space=\"preserve\"> ${XmlTextSanitizer.escapeText(instruction)} </w:instrText></w:r>" +
                                "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" +
                                body +
                                "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>"
                    }

                    else -> "<w:fldSimple w:instr=\"${DocxXmlSupport.attr(instruction)}\">$body</w:fldSimple>"
                }
            }
            // WF-L12: REF field keeps the target anchor and switches.
            is InlineNode.CrossReference -> {
                val switches = buildString {
                    if (node.includeHyperlink) append(" \\h")
                    if (node.includesPageNumber) append(" \\p")
                }
                val instruction = " REF ${node.targetAnchor}$switches"
                "<w:fldSimple w:instr=\"${DocxXmlSupport.attr(instruction.trim())}\">" +
                        run(node.text ?: node.targetAnchor, style) + "</w:fldSimple>"
            }

            // WF-L16: CITATION field preserves the source key.
            is InlineNode.Citation -> {
                val instruction = " CITATION ${node.sourceKey}"
                "<w:fldSimple w:instr=\"${DocxXmlSupport.attr(instruction.trim())}\">" +
                        run(node.text ?: node.sourceKey, style) + "</w:fldSimple>"
            }

            // WF-L17: MERGEFIELD preserves the placeholder name.
            is InlineNode.MailMergeField -> {
                val instruction = " MERGEFIELD ${node.fieldName}"
                "<w:fldSimple w:instr=\"${DocxXmlSupport.attr(instruction.trim())}\">" +
                        run(node.displayText ?: "«${node.fieldName}»", style) + "</w:fldSimple>"
            }

            is InlineNode.Ruby -> node.base.joinToString("") { inline(it, imageIds, plan, style) }
            is InlineNode.TextBox -> node.blocks.joinToString("") { emitBlock(it, imageIds, plan) }
            is InlineNode.Shape -> graphics.shape(node.shapeType, node.text, node.frameStyle)
            is InlineNode.Chart -> "<w:p>${run(graphics.chartLabel(node.chartType.name, node.title))}</w:p>"
            is InlineNode.SmartArt -> "<w:p>${
                run(node.nodes.joinToString(" → ") { it.text }.ifBlank { "SmartArt" })
            }</w:p>"

            is InlineNode.Drawing -> graphics.image(
                node.resourceId,
                node.altText,
                node.title.orEmpty(),
                imageIds,
                node.frameStyle
            )

            is InlineNode.NoteReference -> {
                // WF-L13/L14: real footnote/endnote references when the id map
                // was supplied by the package builder.
                val id = state.noteIds[node.kind to node.referenceId]
                if (id == null) {
                    ""
                } else {
                    val tag = if (node.kind == NoteKind.ENDNOTE) "endnoteReference" else "footnoteReference"
                    "<w:r><w:$tag w:id=\"$id\"/></w:r>"
                }
            }

            is InlineNode.BookmarkBoundary, is InlineNode.CommentBoundary,
            is InlineNode.CommentReference -> ""

            is InlineNode.Opaque -> throw IllegalArgumentException("Cannot export opaque inline content ${node.node.localName}: ${node.node.reason.orEmpty()}")
        }

    fun run(text: String): String = run(text, TextStyle())

    fun run(text: String, style: TextStyle): String {
        val properties = buildString {
            style.characterStyleId?.let {
                append("<w:rStyle w:val=\"${DocxXmlSupport.attr(it)}\"/>")
            }
            if (style.bold == true) append("<w:b/>")
            if (style.italic == true) append("<w:i/>")
            if (style.caps == true) append("<w:caps/>")
            if (style.smallCaps == true) append("<w:smallCaps/>")
            if (style.hidden == true) append("<w:vanish/>")
            style.rightToLeft?.let { append("<w:rtl w:val=\"${if (it) "1" else "0"}\"/>") }
            style.language?.let { append("<w:lang w:val=\"${DocxXmlSupport.attr(it)}\"/>") }
            style.shading?.let { sh ->
                sh.fill?.let { fill ->
                    append(
                        "<w:shd w:val=\"${DocxXmlSupport.attr(sh.pattern ?: "clear")}\" w:fill=\"${
                            DocxXmlSupport.attr(
                                fill.removePrefix("#")
                            )
                        }\"" +
                                (sh.color?.let { " w:color=\"${DocxXmlSupport.attr(it.removePrefix("#"))}\"" }
                                    ?: "") + "/>")
                }
            }
            style.letterSpacingPoints?.let {
                append("<w:spacing w:val=\"${(it * 20).toInt()}\"/>")
            }
            style.kerningPoints?.let {
                append("<w:kern w:val=\"${KerningPolicy.toDocxHalfPoints(it)}\"/>")
            }
            style.positionPoints?.let {
                append("<w:position w:val=\"${KerningPolicy.toDocxHalfPoints(it)}\"/>")
            }
            style.underline?.let { kind ->
                val value = when (kind) {
                    UnderlineKind.NONE -> "none"
                    UnderlineKind.SINGLE -> "single"
                    UnderlineKind.DOUBLE -> "double"
                    UnderlineKind.DOTTED -> "dotted"
                    UnderlineKind.DASHED -> "dash"
                    UnderlineKind.WAVE -> "wave"
                    UnderlineKind.WAVY_DOUBLE -> "wavyDouble"
                }
                val color = style.underlineColor?.takeUnless { it.equals("auto", true) }
                    ?.let { " w:color=\"${DocxXmlSupport.attr(it.removePrefix("#"))}\"" }.orEmpty()
                append("<w:u w:val=\"$value\"$color/>")
            }
            if (style.strike == true || style.strikeKind != null) {
                when (style.strikeKind) {
                    StrikeKind.DOUBLE -> append("<w:dstrike/>")
                    else -> append("<w:strike/>")
                }
            }
            style.color?.let { append("<w:color w:val=\"${DocxXmlSupport.attr(it.removePrefix("#"))}\"/>") }
            style.fontSizePoints?.let {
                append(
                    "<w:sz w:val=\"${
                        FontSizePolicy.toDocxHalfPoints(
                            it
                        )
                    }\"/>"
                )
            }
            if (style.fontAscii != null || style.fontHAnsi != null || style.fontEastAsia != null || style.fontComplexScript != null) {
                append("<w:rFonts")
                style.fontAscii?.let { append(" w:ascii=\"${DocxXmlSupport.attr(it)}\"") }
                style.fontHAnsi?.let { append(" w:hAnsi=\"${DocxXmlSupport.attr(it)}\"") }
                style.fontEastAsia?.let { append(" w:eastAsia=\"${DocxXmlSupport.attr(it)}\"") }
                style.fontComplexScript?.let { append(" w:cs=\"${DocxXmlSupport.attr(it)}\"") }
                append("/>")
            }
            style.highlight?.let { append("<w:highlight w:val=\"${DocxXmlSupport.attr(it)}\"/>") }
            if (style.verticalAlign != null) append("<w:vertAlign w:val=\"${style.verticalAlign.name.lowercase()}\"/>")
        }.takeIf { it.isNotEmpty() }?.let { "<w:rPr>$it</w:rPr>" }.orEmpty()
        val preserve = if (text.firstOrNull()?.isWhitespace() == true || text.lastOrNull()
                ?.isWhitespace() == true
        ) " xml:space=\"preserve\"" else ""
        return "<w:r>$properties<w:t$preserve>${XmlTextSanitizer.escapeText(text)}</w:t></w:r>"
    }
}
