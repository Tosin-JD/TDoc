package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant

/** Assembles the fixed RTF destination order and the header/footer stories. */
internal class RtfDocumentAssembler(
    private val session: RtfWriteSession,
    private val tables: RtfTables = RtfTables(),
    private val listPlans: RtfListPlanBuilder = RtfListPlanBuilder(),
    private val headers: RtfHeaderEmitter = RtfHeaderEmitter(),
    private val body: RtfBodyEmitter = RtfBodyEmitter(session)
) {
    fun build(document: ParsedDocument): ByteArray {
        val out = StringBuilder()
        out.append("{\\rtf1\\ansi\\ansicpg65001\\uc1\\deff0 ")
        val props = tables.collect(document)
        out.append(headers.fontTable(props))
        out.append(headers.colorTable(props))
        out.append(headers.stylesheetTable(document))
        out.append(headers.infoGroup(document))
        val listPlan = listPlans.build(document)
        if (listPlan.literals.isNotEmpty()) {
            session.warnOnce("rtf-lists", "RTF list numbering is approximated with literal markers.")
        }
        document.blocks.forEach { body.emitBlock(it, document, props, listPlan, out) }
        document.headerFooters.forEach { story ->
            val keyword = when (story.kind) {
                HeaderFooterKind.HEADER -> when (story.variant) {
                    HeaderFooterVariant.FIRST -> "headerf"
                    HeaderFooterVariant.EVEN -> "headerl"
                    HeaderFooterVariant.DEFAULT -> "header"
                }

                HeaderFooterKind.FOOTER -> when (story.variant) {
                    HeaderFooterVariant.FIRST -> "footerf"
                    HeaderFooterVariant.EVEN -> "footerl"
                    HeaderFooterVariant.DEFAULT -> "footer"
                }
            }
            out.append("{\\").append(keyword).append(' ')
            story.blocks.forEach { body.emitBlock(it, document, props, listPlan, out) }
            out.append("\\par}")
        }
        out.append('}')
        return out.toString().toByteArray(Charsets.UTF_8)
    }
}
