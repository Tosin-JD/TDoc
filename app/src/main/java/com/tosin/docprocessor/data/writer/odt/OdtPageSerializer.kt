package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.PageStyle

/** Emits page layouts, master pages and their header/footer variants. */
internal class OdtPageSerializer(private val support: OdtXmlSupport) {

    fun layouts(document: ParsedDocument): String =
        document.sections.mapIndexed { index, section ->
            """<style:page-layout style:name="${pageLayoutName(index)}"><style:page-layout-properties${
                pageProperties(section.page)
            }/></style:page-layout>"""
        }.joinToString("")

    fun masters(
        document: ParsedDocument,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String =
        document.sections.mapIndexed { index, section ->
            """<style:master-page style:name="${masterPageName(index)}" style:page-layout-name="${pageLayoutName(index)}">${
                masterPageHeaderFooter(document, section.index, emitter, imagePaths, plan)
            }</style:master-page>"""
        }.joinToString("")

    /**
     * Emits `style:header`/`style:footer` (plus `-first`/`-left` variants)
     * inside each master page. Stories scoped to the section win over
     * unscoped stories per (kind, variant); unscoped stories apply to every
     * section, matching the "linked to previous" fallback.
     */
    private fun masterPageHeaderFooter(
        document: ParsedDocument,
        sectionIndex: Int,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String {
        val scoped = document.headerFooters.filter {
            it.sectionIndices.isNotEmpty() && sectionIndex in it.sectionIndices
        }
        val unscoped = document.headerFooters.filter { it.sectionIndices.isEmpty() }
        val keys = (scoped + unscoped)
            .map { it.kind to it.variant }.distinct()
        return keys.mapNotNull { (kind, variant) ->
            val story = scoped.firstOrNull { it.kind == kind && it.variant == variant }
                ?: unscoped.firstOrNull { it.kind == kind && it.variant == variant }
                ?: return@mapNotNull null
            val suffix = when (variant) {
                HeaderFooterVariant.FIRST -> "-first"
                HeaderFooterVariant.EVEN -> "-left"
                else -> ""
            }
            val tag = when (kind) {
                HeaderFooterKind.HEADER -> "style:header"
                else -> "style:footer"
            }
            val content = emitter.emitBlocks(story.blocks, imagePaths, plan)
            """<$tag$suffix>$content</$tag$suffix>"""
        }.joinToString("")
    }

    private fun pageLayoutName(index: Int) = "TDocPageLayout${index + 1}"
    private fun masterPageName(index: Int) = "TDocMasterPage${index + 1}"

    private fun pageProperties(page: PageStyle): String = buildString {
        page.widthPoints?.let { append(""" fo:page-width="${support.decimal(it)}pt"""") }
        page.heightPoints?.let { append(""" fo:page-height="${support.decimal(it)}pt"""") }
        page.orientation?.let { append(""" style:print-orientation="${it.name.lowercase()}"""") }
        val margins = page.margins
        margins.topPoints?.let { append(""" fo:margin-top="${support.decimal(it)}pt"""") }
        margins.rightPoints?.let { append(""" fo:margin-right="${support.decimal(it)}pt"""") }
        margins.bottomPoints?.let { append(""" fo:margin-bottom="${support.decimal(it)}pt"""") }
        margins.leftPoints?.let { append(""" fo:margin-left="${support.decimal(it)}pt"""") }
        margins.headerPoints?.let { append(""" style:header-height="${support.decimal(it)}pt"""") }
        margins.footerPoints?.let { append(""" style:footer-height="${support.decimal(it)}pt"""") }
        page.columns?.let { append(""" style:columns="$it"""") }
        page.columnSpacingPoints?.let { append(""" style:column-gap="${support.decimal(it)}pt"""") }
        page.verticalAlign?.let { append(""" style:vertical-align="${it.lowercase()}"""") }
        page.pageBorders?.let { borders ->
            val color = borders.top?.color ?: borders.left?.color ?: "#000000"
            val width = borders.top?.widthPoints ?: borders.left?.widthPoints ?: 0.5
            append(""" fo:border="${support.decimal(width)}pt solid ${support.attr(color)}" """)
            append(""" fo:border-left="${support.decimal(width)}pt solid ${support.attr(color)}" """)
            append(""" fo:border-right="${support.decimal(width)}pt solid ${support.attr(color)}" """)
            append(""" fo:border-top="${support.decimal(width)}pt solid ${support.attr(color)}" """)
            append(""" fo:border-bottom="${support.decimal(width)}pt solid ${support.attr(color)}"""")
        }
        page.background?.let { append(""" fo:background-color="${support.attr(it)}"""") }
        // WF-J13/J14: ODF has no line-numbering or document-grid equivalent —
        // those properties are preserved in the model but intentionally not
        // emitted here (Word-only features).
    }
}
