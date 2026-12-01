package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.ListNumberingTemplates
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import org.w3c.dom.Element

/** Parses paragraph numbering metadata into [ListMarker] projections. */
internal class DocxParagraphListMarkerParser(private val context: DocxMapContext) {

    /**
     * Projects the authored numbering metadata into a [ListMarker]. The label is
     * only the initial projection — the editor numbering policy re-renders it
     * from these fields when a document is opened for editing.
     */
    fun parseListMarker(
        paragraph: Element,
        pPr: Element?,
        direct: ParagraphStyle,
        resolved: ParagraphStyle,
        headingLevel: Int?
    ): ListMarker? {
        // Headings with outline numbering must never be mistaken for list items.
        if (headingLevel != null) return null
        val numPr = pPr?.wFirst("numPr")
        val directNumId = numPr?.wFirst("numId")?.wAttr("val")?.takeIf { it.isNotBlank() }
        val styleCandidates = listOfNotNull(direct.styleId, resolved.styleId, resolved.styleName)
        // WF-S3: a style-linked numId must honour the style's own `w:ilvl`;
        // direct `w:numPr` always wins over the style link.
        val (numId, ilvl) = if (directNumId != null) {
            directNumId to (numPr?.wFirst("ilvl")?.wAttr("val")?.toIntOrNull() ?: 0)
        } else {
            val linked = styleCandidates.firstNotNullOfOrNull { candidate ->
                context.numbering.numIdForStyle(candidate)?.let { candidate to it }
                    ?: context.styles.numIdForStyle(candidate)?.let { candidate to it }
            } ?: return null
            linked.second to (context.styles.ilvlForStyle(linked.first) ?: 0)
        }
        val level = context.numbering.resolve(numId, ilvl)
        val ordered = context.numbering.isOrdered(numId, ilvl)
        val sequence = context.listNumbering.nextItem(numId, ilvl)

        val glyph = ListNumberingTemplates.checkboxState(level?.bulletChar ?: level?.levelText)
        val levelCheckbox = context.numbering.checkboxState(numId, ilvl)
        val sdtCheckbox = paragraph.descendantsNs(W14, "checkbox").firstOrNull()
            ?: paragraph.descendantsNs(Ns.W, "sdt").firstOrNull { sdt ->
                sdt.descendantsNs(W14, "checkbox").isNotEmpty() ||
                        sdt.descendantsNs(Ns.W, "tag").any { tag ->
                            tag.wAttr("val")?.contains("checkbox", ignoreCase = true) == true
                        }
            }?.descendantsNs(W14, "checkbox")?.firstOrNull()
        val isCheckbox = glyph?.first == true || levelCheckbox.first || sdtCheckbox != null
        val isChecked = glyph?.second == true || levelCheckbox.second ||
                sdtCheckbox?.attrNs(W14, "checked")?.let {
                    it == "1" || it.equals("true", ignoreCase = true)
                } == true

        val isLegal = level?.isLegal == true ||
                ListNumberingTemplates.isLegalText(level?.levelText)
        // A level override restarts the *list*, not every item in it. Only the
        // first item at this level carries the restart flag.
        val restart = context.numbering.hasStartOverride(numId, ilvl) && sequence == 1
        val format = level?.format ?: if (ordered) "decimal" else "bullet"
        return ListMarker(
            text = context.numbering.marker(numId, ilvl, sequence),
            level = ilvl,
            ordered = ordered,
            numId = numId,
            format = format,
            levelText = level?.levelText,
            startOverride = context.numbering.startOverride(numId, ilvl) ?: level?.start,
            bulletFont = level?.bulletFont,
            bulletSizePoints = level?.bulletSizePoints?.toFloat(),
            templateId = ListNumberingTemplates.templateId(format, isLegal, isCheckbox),
            isLegal = isLegal,
            isCheckbox = isCheckbox,
            isChecked = isChecked,
            restart = restart,
            continueFromListId = if (!restart) context.numbering.previousNumIdWithSameAbstract(numId) else null,
            suffix = level?.suffix ?: ListNumberingTemplates.suffix(level?.levelText, format),
            indentPoints = level?.indentPoints,
            indentHangingPoints = level?.indentHangingPoints,
            markerColor = level?.markerColor,
            markerBold = level?.markerBold,
            markerItalic = level?.markerItalic
        )
    }

    private companion object {
        const val W14 = "http://schemas.microsoft.com/office/word/2010/wordml"
    }
}
