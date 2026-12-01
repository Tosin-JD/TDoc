package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.TocEntry
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.DocumentGridType
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.PageOrientation
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

internal class DocxSectionSerializer {

    /**
     * Full `w:sectPr` body (WF-J7–J18): page size/orientation, margins,
     * columns, vertical alignment, titlePg, page numbering, page borders,
     * line numbering, doc grid and section break type.
     */
    fun sectPrBody(
        style: SectionStyle,
        isLast: Boolean,
        refs: List<DocxHeaderFooterRef>? = null
    ): String = buildString {
        val page = style.page
        refs?.forEach { ref ->
            val wType = when (ref.variant) {
                HeaderFooterVariant.FIRST -> "first"
                HeaderFooterVariant.EVEN -> "even"
                else -> "default"
            }
            val tag = when (ref.kind) {
                HeaderFooterKind.HEADER -> "headerReference"
                else -> "footerReference"
            }
            append("<w:$tag w:type=\"$wType\" r:id=\"${ref.relationshipId}\"/>")
        }
        val w = page.widthPoints?.let { DocxXmlSupport.twips(it) }
        val h = page.heightPoints?.let { DocxXmlSupport.twips(it) }
        if (w != null || h != null) {
            append("<w:pgSz")
            w?.let { append(" w:w=\"$it\"") }
            h?.let { append(" w:h=\"$it\"") }
            if (page.orientation == PageOrientation.LANDSCAPE) {
                append(" w:orient=\"landscape\"")
            }
            append("/>")
        }
        val m = page.margins
        if (m.topPoints != null || m.rightPoints != null || m.bottomPoints != null ||
            m.leftPoints != null || m.headerPoints != null || m.footerPoints != null ||
            m.gutterPoints != null
        ) {
            append("<w:pgMar")
            m.topPoints?.let { append(" w:top=\"${DocxXmlSupport.twips(it)}\"") }
            m.rightPoints?.let { append(" w:right=\"${DocxXmlSupport.twips(it)}\"") }
            m.bottomPoints?.let { append(" w:bottom=\"${DocxXmlSupport.twips(it)}\"") }
            m.leftPoints?.let { append(" w:left=\"${DocxXmlSupport.twips(it)}\"") }
            m.headerPoints?.let { append(" w:header=\"${DocxXmlSupport.twips(it)}\"") }
            m.footerPoints?.let { append(" w:footer=\"${DocxXmlSupport.twips(it)}\"") }
            m.gutterPoints?.let { append(" w:gutter=\"${DocxXmlSupport.twips(it)}\"") }
            append("/>")
        }
        val columns = page.columns
        if (columns != null && columns > 1) {
            append("<w:cols w:num=\"$columns\"")
            page.columnSpacingPoints?.let { append(" w:space=\"${DocxXmlSupport.twips(it)}\"") }
            if (page.columnWidths.isNotEmpty()) append(" w:equalWidth=\"0\"")
            append(">")
            page.columnWidths.forEach { width ->
                append("<w:col")
                width?.let { append(" w:w=\"${DocxXmlSupport.twips(it)}\"") }
                append("/>")
            }
            append("</w:cols>")
        }
        page.verticalAlign?.let { append("<w:vAlign w:val=\"${it.lowercase()}\"/>") }
        if (style.hasDifferentFirstPage) append("<w:titlePg/>")
        style.pageNumberStart?.let { append("<w:pgNumType w:start=\"$it\"/>") }
        page.pageBorders?.let { borders ->
            append("<w:pgBorders")
            page.pageBorderOffset?.let { append(" w:offsetFrom=\"${it.lowercase()}\"") }
            append(">")
            borderSide("top", borders.top)
            borderSide("left", borders.left)
            borderSide("bottom", borders.bottom)
            borderSide("right", borders.right)
            append("</w:pgBorders>")
        }
        page.lineNumbering?.let { ln ->
            append("<w:lnNumType w:countBy=\"${ln.countBy}\" w:start=\"${ln.start}\"")
            ln.distancePoints?.let { append(" w:distance=\"${DocxXmlSupport.twips(it)}\"") }
            append(
                " w:restart=\"${
                    ln.restart.name.lowercase().replaceFirstChar { c -> c.uppercase() }.replace("New", "new")
                }\"/>"
            )
        }
        page.docGrid?.let { grid ->
            if (grid.type != DocumentGridType.DEFAULT) {
                append(
                    "<w:docGrid w:type=\"${
                        grid.type.name.lowercase().replaceFirstChar { c -> c.uppercase() }.replace("Lines", "lines")
                    }\""
                )
                grid.linePitchPoints?.let { append(" w:linePitch=\"${DocxXmlSupport.twips(it)}\"") }
                grid.charSpacePoints?.let { append(" w:charSpace=\"${DocxXmlSupport.twips(it)}\"") }
                append("/>")
            }
        }
        if (!isLast && style.type != null) {
            val type = SectionBreakType.fromString(style.type)
            if (type != SectionBreakType.NEXT_PAGE) {
                append("<w:type w:val=\"${type.docxValue}\"/>")
            }
        }
    }

    private fun StringBuilder.borderSide(name: String, border: Border?) {
        border ?: return
        val valAttr = border.style ?: "single"
        val sz = border.widthPoints?.let { (it * 8).toInt() } ?: 4
        append("<w:$name w:val=\"${valAttr.lowercase()}\" w:sz=\"$sz\"")
        border.space?.let { append(" w:space=\"${(it * 20).toInt()}\"") }
        border.color?.let { append(" w:color=\"${DocxXmlSupport.attr(it)}\"") }
        append("/>")
    }

    fun defaultIndexInstruction(kind: IndexKind): String = when (kind) {
        IndexKind.TABLE_OF_CONTENTS -> "TOC \\o \"1-3\" \\h \\z \\u"
        IndexKind.TABLE_OF_FIGURES -> "TOC \\c \"Figure\" \\h"
        IndexKind.TABLE_OF_TABLES -> "TOC \\c \"Table\" \\h"
        IndexKind.TABLE_OF_EQUATIONS -> "TOC \\c \"Equation\" \\h"
        IndexKind.ALPHABETICAL -> "INDEX \\c \"2\" \\e \"\" \\h \"A\""
        IndexKind.BIBLIOGRAPHY -> "BIBLIOGRAPHY \\l 1033"
        else -> kind.name
    }

    /** Cached field result for an [BlockNode.IndexBlock]: text, tab, page, break per entry. */
    fun indexResultInlines(node: BlockNode.IndexBlock): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        fun entries(list: List<TocEntry>, depth: Int) {
            list.forEach { entry ->
                out += InlineNode.Text("    ".repeat(depth) + entry.text)
                out += InlineNode.Tab()
                out += InlineNode.Text(entry.pageNumber?.toString().orEmpty())
                out += InlineNode.Break(BreakKind.LINE)
                entries(entry.subEntries, depth + 1)
            }
        }
        entries(node.entries, 0)
        node.textEntries.forEach { text ->
            out += InlineNode.Text(text)
            out += InlineNode.Break(BreakKind.LINE)
        }
        if (out.lastOrNull() is InlineNode.Break) out.removeLast()
        return out.ifEmpty { listOf(InlineNode.Text("")) }
    }
}
