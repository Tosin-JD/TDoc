package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterReference
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.model.DocumentElement
import org.w3c.dom.Element

/**
 * Maps `w:sectPr` to legacy section properties and resolves its header/footer
 * references through the document's relationship map and package parts.
 */
internal class DocxSectionParser {

    /** Builds section properties for the one-based [sectionIndex]. */
    fun parseSectionProperties(sectPr: Element, sectionIndex: Int): SectionProperties {
        val pageSize = sectPr.firstChild("pgSz")
        val pageMargins = sectPr.firstChild("pgMar")
        val columns = sectPr.firstChild("cols")
        fun references(tag: String): List<HeaderFooterReference> = sectPr.children(tag).map {
            HeaderFooterReference(
                relationshipId = it.attribute("id"),
                type = it.attribute("type")
            )
        }
        return SectionProperties(
            sectionIndex = sectionIndex,
            source = "word/document.xml",
            type = sectPr.firstChild("type")?.attribute("val"),
            pageWidth = pageSize?.attribute("w")?.toIntOrNull(),
            pageHeight = pageSize?.attribute("h")?.toIntOrNull(),
            orientation = pageSize?.attribute("orient"),
            headerEdge = pageMargins?.attribute("header")?.toIntOrNull(),
            footerEdge = pageMargins?.attribute("footer")?.toIntOrNull(),
            gutter = pageMargins?.attribute("gutter")?.toIntOrNull(),
            margins = EdgeInsets(
                top = pageMargins?.attribute("top")?.toIntOrNull(),
                right = pageMargins?.attribute("right")?.toIntOrNull(),
                bottom = pageMargins?.attribute("bottom")?.toIntOrNull(),
                left = pageMargins?.attribute("left")?.toIntOrNull()
            ),
            columnCount = columns?.attribute("num")?.toIntOrNull(),
            pageNumberStart = sectPr.firstChild("pgNumType")?.attribute("start")?.toIntOrNull(),
            headerReferences = references("headerReference"),
            footerReferences = references("footerReference")
        )
    }

    /** Resolves every header/footer reference to a [DocumentElement.HeaderFooter]. */
    fun parseSectionHeadersFooters(
        sectPr: Element,
        relationships: Map<String, String>,
        docxPackage: DocxPackage
    ): List<DocumentElement> {
        val elements = mutableListOf<DocumentElement>()

        fun parseRef(type: String, kind: HeaderFooterKind) {
            sectPr.children(type).forEach { ref ->
                val rId = ref.attribute("id") ?: return@forEach
                val target = relationships[rId] ?: return@forEach
                val xml = docxPackage.xml(target) ?: return@forEach
                val text = xml.documentElement.textContent.trim()
                elements += DocumentElement.HeaderFooter(
                    content = HeaderFooterContent(
                        kind = kind,
                        variant = ref.attribute("type") ?: "default",
                        text = text,
                        paragraphCount = xml.documentElement.descendants("p").size,
                        tableCount = xml.documentElement.descendants("tbl").size
                    )
                )
            }
        }

        parseRef("headerReference", HeaderFooterKind.HEADER)
        parseRef("footerReference", HeaderFooterKind.FOOTER)

        return elements
    }
}
