package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle

internal class DocxBodySerializer(
    private val state: DocxSerializationState,
    private val paragraphProperties: DocxParagraphProperties,
    private val inline: DocxInlineSerializer,
    private val graphics: DocxGraphicSerializer,
    private val sections: DocxSectionSerializer
) {

    fun block(node: BlockNode, imageIds: Map<String, String>, plan: DocxNumberingPlan): String = when (node) {
        is BlockNode.Paragraph -> paragraphProperties.paragraph(
            node.inlines,
            node.style,
            node.listMarker,
            plan,
            imageIds
        )

        is BlockNode.Heading -> paragraphProperties.paragraph(
            node.inlines,
            node.style.copy(styleId = node.style.styleId ?: "Heading${node.level.coerceIn(1, 9)}"),
            null,
            plan,
            imageIds
        )

        is BlockNode.ListBlock -> node.items.joinToString("") { item ->
            val itemMarker = item.marker ?: plan.synthesized[item]
            item.blocks.joinToString("") { child ->
                when (child) {
                    is BlockNode.Paragraph -> paragraphProperties.paragraph(
                        child.inlines,
                        child.style,
                        child.listMarker ?: itemMarker,
                        plan,
                        imageIds
                    )

                    else -> block(child, imageIds, plan)
                }
            }
        }

        is BlockNode.ListItem -> {
            val itemMarker = node.marker
            node.blocks.joinToString("") { child ->
                when (child) {
                    is BlockNode.Paragraph -> paragraphProperties.paragraph(
                        child.inlines,
                        child.style,
                        child.listMarker ?: itemMarker,
                        plan,
                        imageIds
                    )

                    else -> block(child, imageIds, plan)
                }
            }
        }

        is BlockNode.Table -> """<w:tbl><w:tblPr><w:tblW w:w="0" w:type="auto"/></w:tblPr>${
            node.rows.joinToString("") { row ->
                "<w:tr>${
                    row.cells.joinToString(
                        ""
                    ) { cell ->
                        "<w:tc>${
                            cell.blocks.joinToString("") { block(it, imageIds, plan) }.ifBlank { "<w:p/>" }
                        }</w:tc>"
                    }
                }</w:tr>"
            }
        }</w:tbl>"""

        is BlockNode.TableRow, is BlockNode.TableCell -> ""
        is BlockNode.Figure -> "<w:p>${
            graphics.image(
                node.resourceId,
                node.altText,
                "",
                imageIds,
                node.frameStyle
            )
        }${node.caption.joinToString("") { inline.inline(it, imageIds, plan) }}</w:p>"

        is BlockNode.PageBreak -> "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"
        is BlockNode.HorizontalRule -> {
            val style = node.style
            val sz = (style.thicknessPoints * 8).toInt().coerceIn(2, 96)
            val hex = style.color?.removePrefix("#")
            val color = if (hex != null && hex.length == 6 &&
                hex.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' }
            ) hex else "auto"
            "<w:p><w:pPr><w:spacing w:before=\"120\" w:after=\"120\"/><w:pBdr><w:bottom w:val=\"single\" w:sz=\"$sz\" w:space=\"1\" w:color=\"$color\"/></w:pBdr></w:pPr></w:p>"
        }

        is BlockNode.SectionBreak -> "<w:p><w:pPr><w:sectPr>${
            sections.sectPrBody(
                node.style,
                isLast = false,
                refs = state.sectionRefs[node.style.index]
            )
        }</w:sectPr></w:pPr></w:p>"

        is BlockNode.TextBox -> node.blocks.joinToString("") { block(it, imageIds, plan) }
        is BlockNode.Shape -> graphics.shape(node.shapeType, node.text, node.frameStyle)
        is BlockNode.WordArt -> "<w:p>${
            inline.run(
                node.text,
                node.textStyle.copy(bold = true, fontSizePoints = node.textStyle.fontSizePoints?.times(1.5))
            )
        }</w:p>"

        is BlockNode.Chart -> "<w:p>${inline.run(graphics.chartLabel(node.chartType.name, node.title))}</w:p>"
        is BlockNode.SmartArt -> "<w:p>${
            inline.run(node.nodes.joinToString(" → ") { it.text }.ifBlank { "SmartArt" })
        }</w:p>"

        is BlockNode.Icon -> "<w:p>${inline.run("Icon: ${node.iconName}")}</w:p>"
        is BlockNode.OleObject -> "<w:p>${inline.run("Embedded object: ${node.info.description ?: node.info.kind}")}</w:p>"
        is BlockNode.Equation -> {
            // WF-P7: verbatim OMML when preserved; otherwise generate OMML
            // from the linear/AST form; final fallback is plain text.
            val omml = node.omml?.takeIf { it.isNotBlank() }
                ?: node.linear?.takeIf { it.isNotBlank() }?.let {
                    DocxOmmlSerializer.toOmml(it)
                }
                ?: node.latex?.takeIf { it.isNotBlank() }?.let {
                    DocxOmmlSerializer.toOmml(it)
                }
            if (omml != null) {
                "<w:p>$omml</w:p>"
            } else {
                "<w:p>${inline.run("Equation")}</w:p>"
            }
        }

        is BlockNode.Media -> "<w:p>${inline.run(node.caption ?: "Media: ${node.sourceUri}")}</w:p>"
        is BlockNode.IndexBlock -> {
            // WF-L6–L10/L16: emit the field code plus a cached result so the
            // consumer can regenerate; local IndexBlock rendering stays in-app.
            val instruction = node.fieldInstruction ?: sections.defaultIndexInstruction(node.kind)
            val resultInlines = sections.indexResultInlines(node)
            "<w:p>${inline.run(node.title ?: node.kind.name, TextStyle(bold = true))}</w:p>" +
                    "<w:p><w:fldSimple w:instr=\"${DocxXmlSupport.attr(instruction)}\">" +
                    resultInlines.joinToString("") { inline.inline(it, imageIds, plan) } +
                    "</w:fldSimple></w:p>"
        }

        is BlockNode.NoteBody -> node.blocks.joinToString("") { block(it, imageIds, plan) }
        is BlockNode.RevisionBlock -> node.blocks.joinToString("") { block(it, imageIds, plan) }
        is BlockNode.NoteSeparator -> "<w:p><w:pPr><w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"1\" w:color=\"auto\"/></w:pBdr></w:pPr></w:p>"
        is BlockNode.NoteContinuationHeader -> "<w:p><w:r><w:t>Continued</w:t></w:r></w:p>"
        is BlockNode.Opaque -> throw IllegalArgumentException("Cannot export opaque block ${node.node.localName}: ${node.node.reason.orEmpty()}")
    }
}
