package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.resolve.DocxParagraphProperties
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionDetails
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element

/** Maps `w:p` (and `w:pPr`) into [BlockNode.Paragraph] or [BlockNode.Heading]. */
class DocxParagraphMapper(private val context: DocxMapContext) {

    private val runMapper = DocxRunMapper(context)
    private val inlineParser = DocxInlineContainerParser(context, runMapper)
    private val listMarkerParser = DocxParagraphListMarkerParser(context)

    /** Threaded from [DocxBlockMapper] so runs can map shapes with text payload. */
    fun attach(blockMapper: DocxBlockMapper) {
        runMapper.attach(blockMapper)
    }

    /** Parses a `w:p` element into a paragraph, heading, or equation block. */
    fun parseParagraph(paragraph: Element): BlockNode {
        val pPr = paragraph.wFirst("pPr")
        val direct = DocxParagraphProperties.parse(pPr)
        val resolvedStyle = context.styles.paragraphStyle(direct.styleId).mergedWith(direct)
            // R-07: resolve `w:shd` themeFill/themeColor references to concrete colours.
            .let { style ->
                style.copy(shading = style.shading?.let(context.theme::resolveShading))
            }
        val baseRunStyle = resolvedStyle.defaultRunStyle ?: TextStyle()
        val inlines = inlineParser.parseInlineContainer(paragraph, baseRunStyle)
        val revisionWrapped = formatChangeWrap(pPr, inlines)

        val headingLevel = headingLevel(direct, resolvedStyle)
        if (headingLevel != null && inlines.isNotEmpty()) {
            return BlockNode.Heading(
                inlines = revisionWrapped,
                level = headingLevel,
                style = resolvedStyle,
                anchor = SourceAnchor(context.part, "w:p")
            )
        }

        // WF-P7: a paragraph consisting solely of OMML math becomes a
        // first-class equation block (editable, renderable, re-exportable).
        val mathOnly = equationOnlyOmml(revisionWrapped)
        if (mathOnly != null) return mathOnly

        val listMarker = listMarkerParser.parseListMarker(paragraph, pPr, direct, resolvedStyle, headingLevel)
        return BlockNode.Paragraph(
            inlines = revisionWrapped,
            style = resolvedStyle,
            listMarker = listMarker,
            anchor = SourceAnchor(context.part, "w:p")
        )
    }

    /** Parses mixed inline content; exposed for reuse by inline/block mappers. */
    fun parseInlineContainer(container: Element, baseRunStyle: TextStyle): List<InlineNode> =
        inlineParser.parseInlineContainer(container, baseRunStyle)

    /**
     * Returns a [BlockNode.Equation] when [inlines] contains exactly one OMML
     * opaque fragment (plus optional whitespace text). Otherwise null.
     */
    private fun equationOnlyOmml(inlines: List<InlineNode>): BlockNode.Equation? {
        val opaque = inlines.filterIsInstance<InlineNode.Opaque>()
        if (opaque.size != 1) return null
        val node = opaque.single().node
        val isMath = node.localName == "oMath" || node.localName == "oMathPara"
        if (!isMath) return null
        val hasOtherContent = inlines.any {
            it !is InlineNode.Opaque &&
                    (it !is InlineNode.Text || it.text.isNotBlank())
        }
        if (hasOtherContent) return null
        val parsed = DocxOmmlMapper.parseXml(node.serializedXml)
        return BlockNode.Equation(
            linear = parsed.linear.ifBlank { null },
            omml = node.serializedXml,
            latex = parsed.linear.ifBlank { null },
            anchor = SourceAnchor(context.part, "m:oMath")
        )
    }

    /** `w:pPrChange` marks a paragraph-format revision; keep the current
     *  formatting visible inside a FORMAT_CHANGE revision node. */
    private fun formatChangeWrap(pPr: Element?, inlines: List<InlineNode>): List<InlineNode> {
        DocxChangeMarkers.warnUnhandled(pPr, context.diagnostics, "w:pPr")
        val change = pPr?.wFirst("pPrChange") ?: return inlines
        context.diagnostics.warning(
            "w:pPrChange",
            "Current paragraph formatting retained; old paragraph-property snapshot preserved as revision details"
        )
        return listOf(
            InlineNode.Revision(
                kind = RevisionKind.FORMAT_CHANGE,
                author = change.wAttr("author"),
                date = change.wAttr("date"),
                children = inlines,
                details = RevisionDetails(
                    changeId = change.wAttr("id")?.takeIf { it.isNotBlank() },
                    rsid = change.wAttr("rsid")?.takeIf { it.isNotBlank() },
                    kind = RevisionKind.FORMAT_CHANGE,
                    author = change.wAttr("author"),
                    date = change.wAttr("date"),
                    oldProperties = DocxChangeMarkers.oldPropertiesSnapshot(
                        change, context.part, "w:pPrChange"
                    )
                ),
                anchor = SourceAnchor(context.part, "w:pPrChange", nativeId = change.wAttr("id"))
            )
        )
    }

    private fun headingLevel(direct: ParagraphStyle, resolved: ParagraphStyle): Int? {
        val name = (resolved.styleName ?: direct.styleName ?: resolved.styleId ?: direct.styleId)?.lowercase()
            ?: return (direct.outlineLevel ?: resolved.outlineLevel)?.plus(1)
        Regex("heading\\s*(\\d+)").find(name)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        val outline = direct.outlineLevel ?: resolved.outlineLevel
        return outline?.plus(1)
    }
}
