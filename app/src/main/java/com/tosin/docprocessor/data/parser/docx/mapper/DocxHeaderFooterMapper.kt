package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.opc.OpcPackage
import com.tosin.docprocessor.data.parser.docx.resolve.DocxNumberingResolver
import com.tosin.docprocessor.data.parser.docx.resolve.DocxSectionProperties
import com.tosin.docprocessor.data.parser.docx.resolve.DocxStyleResolver
import com.tosin.docprocessor.domain.document.model.DocumentSettings
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import org.w3c.dom.Element

/** Maps `w:sectPr`, section references, and header/footer stories. */
internal class DocxHeaderFooterMapper(
    private val opc: OpcPackage,
    private val mainPart: String,
    private val styleResolver: DocxStyleResolver,
    private val numbering: DocxNumberingResolver,
    private val resources: ResourceCollector,
    private val diagnostics: DiagnosticsCollector
) {

    /** Collects section styles from `w:sectPr` nodes in document order. */
    fun collectSections(body: Element, settings: DocumentSettings): List<SectionStyle> {
        return collectSectPrs(body).mapIndexed { index, sectPr ->
            DocxSectionProperties.parse(sectPr, index + 1, settings.evenAndOddHeaders)
        }
    }

    /** Parses header/footer stories referenced by section properties. */
    fun parseHeaderFooters(body: Element, settings: DocumentSettings): List<HeaderFooterStory> {
        val sectPrs = collectSectPrs(body)

        val stories = mutableListOf<HeaderFooterStory>()
        val storyIndexByKey = mutableMapOf<String, Int>()
        sectPrs.forEachIndexed { sectIndex, sectPr ->
            parseReferences(
                sectPr,
                "headerReference",
                HeaderFooterKind.HEADER,
                stories,
                storyIndexByKey,
                sectIndex + 1,
                settings
            )
            parseReferences(
                sectPr,
                "footerReference",
                HeaderFooterKind.FOOTER,
                stories,
                storyIndexByKey,
                sectIndex + 1,
                settings
            )
        }
        return stories
    }

    private fun parseReferences(
        sectPr: Element,
        tag: String,
        kind: HeaderFooterKind,
        stories: MutableList<HeaderFooterStory>,
        storyIndexByKey: MutableMap<String, Int>,
        sectionIndex: Int,
        settings: DocumentSettings
    ) {
        sectPr.w(tag).forEach { reference ->
            val relId = reference.wAttr("id") ?: return@forEach
            val target = opc.relationshipsFor(mainPart)[relId]?.target ?: return@forEach
            val variant = variantOf(reference.wAttr("type"))
            val key = "$target|${kind.name}|${variant.name}"
            storyIndexByKey[key]?.let { existing ->
                // Same story referenced by another section: widen its scope.
                val story = stories[existing]
                stories[existing] = story.copy(sectionIndices = story.sectionIndices + sectionIndex)
                return@forEach
            }
            val context = DocxMapContext(
                part = target,
                opc = opc,
                styles = styleResolver,
                numbering = numbering,
                resources = resources,
                diagnostics = DiagnosticsCollector(target),
                evenAndOddHeaders = settings.evenAndOddHeaders
            )
            val headerFooterDocument = opc.document(target)
            val root = headerFooterDocument?.documentElement?.wFirst("hdr")
                ?: headerFooterDocument?.documentElement?.wFirst("ftr")
            val blocks =
                root?.let { DocxBlockMapper(context).also { it.attach(DocxTableMapper(context, it)) }.parseBlocks(it) }
                    .orEmpty()
            stories += HeaderFooterStory(
                kind = kind,
                variant = variant,
                blocks = blocks,
                anchor = SourceAnchor(target, tag),
                sectionIndices = setOf(sectionIndex)
            )
            storyIndexByKey[key] = stories.lastIndex
        }
    }

    /**
     * All `w:sectPr` elements in flow order. Mirrors [DocxBlockMapper]'s
     * recursion (paragraphs, tables→cells, SDTs, block-level revisions) so
     * section indices and header/footer scoping never diverge from the blocks
     * the parser actually emits (WF-H8).
     */
    private fun collectSectPrs(container: Element): List<Element> {
        val output = mutableListOf<Element>()

        fun walk(element: Element) {
            val children = element.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                when {
                    child.matchesNs(Ns.W, "p") ->
                        child.wFirst("pPr")?.wFirst("sectPr")?.let(output::add)

                    child.matchesNs(Ns.W, "sectPr") -> output += child

                    child.matchesNs(Ns.W, "tbl") ->
                        child.w("tr").forEach { row -> row.w("tc").forEach(::walk) }

                    child.matchesNs(Ns.W, "sdt") ->
                        child.wFirst("sdtContent")?.let(::walk)

                    child.matchesNs(Ns.W, "ins") || child.matchesNs(Ns.W, "del") ||
                            child.matchesNs(Ns.W, "moveFrom") || child.matchesNs(Ns.W, "moveTo") ->
                        walk(child)
                }
            }
        }

        walk(container)
        return output
    }

    private fun variantOf(type: String?): HeaderFooterVariant = when (type?.lowercase()) {
        "first" -> HeaderFooterVariant.FIRST
        "even" -> HeaderFooterVariant.EVEN
        else -> HeaderFooterVariant.DEFAULT
    }
}
