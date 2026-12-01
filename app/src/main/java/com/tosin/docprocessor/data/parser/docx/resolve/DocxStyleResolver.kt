package com.tosin.docprocessor.data.parser.docx.resolve

import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TableBandFlags
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import com.tosin.docprocessor.domain.document.model.style.TableRegionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Resolves `word/styles.xml` into a [StyleCatalogue] with `basedOn` inheritance
 * resolved and cycle-safe. Immutable once built.
 */
class DocxStyleResolver private constructor(
    private val paragraphStyles: Map<String, RawStyle>,
    private val characterStyles: Map<String, RawStyle>,
    private val tableStyles: Map<String, RawStyle>,
    val defaultParagraphStyle: ParagraphStyle,
    val defaultTextStyle: TextStyle,
    /** `w:latentStyles` definition for style-picker sorting/visibility (S-04). */
    val latentStyles: com.tosin.docprocessor.domain.document.model.style.LatentStylesDefinition =
        com.tosin.docprocessor.domain.document.model.style.LatentStylesDefinition()
) {

    private val paragraphCache = HashMap<String, ParagraphStyle>()
    private val textCache = HashMap<String, TextStyle>()
    private val tableCache = HashMap<String, TableStyle>()

    fun paragraphStyle(styleId: String?): ParagraphStyle {
        if (styleId == null) return defaultParagraphStyle
        return paragraphCache.getOrPut(styleId) {
            val raw = paragraphStyles[styleId] ?: return@getOrPut defaultParagraphStyle
            val chain = inheritanceChain(raw, paragraphStyles)
            var result = defaultParagraphStyle
            chain.forEach { result = result.mergedWith(it.paragraphStyle) }
            val runStyle = chain.fold(TextStyle()) { acc, style -> acc.mergedWith(style.runStyle) }
            val mergedRun = defaultTextStyle.mergedWith(runStyle)
            result.copy(
                styleId = raw.id,
                styleName = raw.name,
                basedOn = raw.basedOn,
                next = raw.next,
                defaultRunStyle = mergedRun
            )
        }
    }

    fun characterStyle(styleId: String?): TextStyle {
        if (styleId == null) return defaultTextStyle
        return textCache.getOrPut(styleId) {
            val raw = characterStyles[styleId] ?: return@getOrPut defaultTextStyle
            val chain = inheritanceChain(raw, characterStyles)
            chain.fold(defaultTextStyle) { acc, style -> acc.mergedWith(style.runStyle) }
        }
    }

    fun tableStyle(styleId: String?): TableStyle {
        if (styleId == null) return TableStyle()
        return tableCache.getOrPut(styleId) {
            val raw = tableStyles[styleId]
            if (raw == null) return@getOrPut TableStyle()
            val chain = inheritanceChain(raw, tableStyles)
            val folded = chain.fold(TableStyle()) { acc, style -> acc.mergedWith(style.tableStyle) }
            // Built-in style IDs are identities, not permission to invent
            // border declarations omitted from styles.xml.
            folded.copy(styleId = raw.id, styleName = raw.name)
        }
    }

    private fun isBuiltInTableGrid(idOrName: String?): Boolean {
        if (idOrName == null) return false
        val clean = idOrName.replace(" ", "").lowercase()
        return clean == "tablegrid" || clean.startsWith("tablegrid")
    }

    fun numIdForStyle(styleId: String?): String? =
        styleId?.let { paragraphStyles[it]?.numId }

    /** `w:numPr/w:ilvl` authored on a paragraph style (WF-S3). */
    fun ilvlForStyle(styleId: String?): Int? =
        styleId?.let { paragraphStyles[it]?.numIlvl }

    fun styleLinks(): Map<String, String> =
        paragraphStyles.values.mapNotNull { style -> style.numId?.let { style.id to it } }.toMap()

    fun catalogue(): StyleCatalogue = StyleCatalogue(
        paragraphStyles = paragraphStyles.mapValues { (id, _) -> paragraphStyle(id) },
        textStyles = characterStyles.mapValues { (id, _) -> characterStyle(id) },
        tableStyles = tableStyles.mapValues { (id, _) -> tableStyle(id) },
        latentStyles = latentStyles,
        defaultParagraphStyle = defaultParagraphStyle,
        defaultTextStyle = defaultTextStyle
    )

    private fun inheritanceChain(style: RawStyle, pool: Map<String, RawStyle>): List<RawStyle> {
        val chain = mutableListOf<RawStyle>()
        val visited = mutableSetOf<String>()
        var current: RawStyle? = style
        while (current != null && visited.add(current.id)) {
            chain += current
            current = current.basedOn?.let(pool::get)
        }
        return chain.reversed()
    }

    private data class RawStyle(
        val id: String,
        val type: String,
        val name: String?,
        val basedOn: String?,
        val next: String?,
        val isDefault: Boolean,
        val paragraphStyle: ParagraphStyle,
        val runStyle: TextStyle,
        val numId: String?,
        val numIlvl: Int?,
        val tableStyle: TableStyle
    )

    companion object {
        fun parse(document: Document?): DocxStyleResolver {
            val empty = DocxStyleResolver(emptyMap(), emptyMap(), emptyMap(), ParagraphStyle(), TextStyle())
            if (document == null) return empty
            val root = document.documentElement ?: return empty

            var defaultParagraph = ParagraphStyle()
            var defaultText = TextStyle()
            root.wFirst("docDefaults")?.let { docDefaults ->
                defaultText = DocxRunProperties.parse(docDefaults.wFirst("rPrDefault")?.wFirst("rPr"))
                defaultParagraph = DocxParagraphProperties.parse(
                    docDefaults.wFirst("pPrDefault")?.wFirst("pPr")
                )
            }

            val paragraphs = linkedMapOf<String, RawStyle>()
            val characters = linkedMapOf<String, RawStyle>()
            val tables = linkedMapOf<String, RawStyle>()

            root.w("style").forEach { style ->
                val id = style.wAttr("styleId") ?: return@forEach
                val type = style.wAttr("type")?.lowercase() ?: "paragraph"
                // S-04: `w:link` (linked character style), `w:uiPriority`,
                // `w:qFormat` are style-level metadata.
                val uiPriority = style.wFirst("uiPriority")?.wAttr("val")?.toIntOrNull()
                val qFormat = DocxRunProperties.onOff(style.wFirst("qFormat")) == true
                val linkedStyleId = style.wFirst("link")?.wAttr("val")?.takeIf { it.isNotBlank() }
                val raw = RawStyle(
                    id = id,
                    type = type,
                    name = style.wFirst("name")?.wAttr("val"),
                    basedOn = style.wFirst("basedOn")?.wAttr("val"),
                    next = style.wFirst("next")?.wAttr("val"),
                    isDefault = style.wAttr("default") == "1" || style.wAttr("default") == "true",
                    paragraphStyle = DocxParagraphProperties.parse(style.wFirst("pPr")).let {
                        it.copy(
                            linkedStyleId = linkedStyleId,
                            uiPriority = uiPriority,
                            qFormat = qFormat
                        )
                    },
                    runStyle = DocxRunProperties.parse(style.wFirst("rPr")).let {
                        it.copy(uiPriority = uiPriority, qFormat = qFormat)
                    },
                    numId = style.wFirst("pPr")?.wFirst("numPr")?.wFirst("numId")?.wAttr("val"),
                    numIlvl = style.wFirst("pPr")?.wFirst("numPr")?.wFirst("ilvl")?.wAttr("val")?.toIntOrNull(),
                    tableStyle = parseTableStyle(style)
                )
                when (type) {
                    "character" -> characters[id] = raw
                    "table" -> tables[id] = raw
                    else -> paragraphs[id] = raw
                }
            }

            val resolver = DocxStyleResolver(paragraphs, characters, tables, defaultParagraph, defaultText)
            // A default style may itself define the document defaults.
            val defaultStyleId = paragraphs.values.firstOrNull { it.isDefault }?.id
            val resolvedDefaults =
                if (defaultStyleId != null) resolver.paragraphStyle(defaultStyleId) else defaultParagraph
            return DocxStyleResolver(
                paragraphs, characters, tables, resolvedDefaults, defaultText,
                latentStyles = parseLatentStyles(root.wFirst("latentStyles"))
            )
        }

        /** Parses `w:latentStyles` + `w:lsdException` children (S-04). */
        private fun parseLatentStyles(latent: Element?):
                com.tosin.docprocessor.domain.document.model.style.LatentStylesDefinition {
            if (latent == null) {
                return com.tosin.docprocessor.domain.document.model.style.LatentStylesDefinition()
            }
            fun onOff(el: Element?, attr: String, default: Boolean): Boolean =
                el?.wAttr(attr)?.let { v ->
                    !(v.equals("0", true) || v.equals("false", true) || v.equals("off", true))
                } ?: default

            val exceptions = latent.w("lsdException").mapNotNull { ex ->
                val name = ex.wAttr("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                name to com.tosin.docprocessor.domain.document.model.style.LatentStyleException(
                    name = name,
                    uiPriority = ex.wAttr("uiPriority")?.toIntOrNull(),
                    semiHidden = onOff(ex, "semiHidden", true),
                    unhideWhenUsed = onOff(ex, "unhideWhenUsed", true),
                    qFormat = onOff(ex, "qFormat", false),
                    locked = onOff(ex, "locked", false)
                )
            }.toMap()
            return com.tosin.docprocessor.domain.document.model.style.LatentStylesDefinition(
                defLockedState = onOff(latent, "defLockedState", false),
                defUIPriority = latent.wAttr("defUIPriority")?.toIntOrNull() ?: 99,
                defSemiHidden = onOff(latent, "defSemiHidden", true),
                defUnhideWhenUsed = onOff(latent, "defUnhideWhenUsed", true),
                defQFormat = onOff(latent, "defQFormat", false),
                count = latent.wAttr("count")?.toIntOrNull() ?: exceptions.size,
                exceptions = exceptions
            )
        }

        private fun parseTableStyle(style: Element): TableStyle {
            val tblPr = style.wFirst("tblPr")
            val regions = linkedMapOf<TableRegion, TableRegionStyle>()
            style.w("tblStylePr").forEach { stylePr ->
                val region = TableRegion.fromOoxml(stylePr.wAttr("type")) ?: return@forEach
                val regionTblPr = stylePr.wFirst("tblPr")
                val regionTcPr = stylePr.wFirst("tcPr")
                regions[region] = TableRegionStyle(
                    shading = shadingOf(regionTcPr?.wFirst("shd") ?: regionTblPr?.wFirst("shd")),
                    borders = DocxBorderProperties.parseCellBorders(
                        regionTcPr?.wFirst("tcBorders") ?: regionTblPr?.wFirst("tblBorders")
                    ),
                    cellMargins = DocxBorderProperties.parseCellMargins(
                        regionTcPr?.wFirst("tcMar") ?: regionTblPr?.wFirst("tblCellMar")
                    ),
                    runStyle = DocxRunProperties.parse(stylePr.wFirst("rPr")).takeIf { it != TextStyle() },
                    paragraphStyle = DocxParagraphProperties.parse(stylePr.wFirst("pPr"))
                        .takeIf { it != ParagraphStyle() }
                )
            }
            return TableStyle(
                styleName = style.wFirst("name")?.wAttr("val"),
                borders = DocxBorderProperties.parseCellBorders(tblPr?.wFirst("tblBorders")),
                insideBorders = DocxBorderProperties.parseInsideBorders(tblPr?.wFirst("tblBorders")),
                cellMargins = DocxBorderProperties.parseCellMargins(tblPr?.wFirst("tblCellMar")),
                banding = TableBandFlags(
                    firstRow = hasStylePr(style, "firstRow"),
                    lastRow = hasStylePr(style, "lastRow"),
                    firstColumn = hasStylePr(style, "firstCol"),
                    lastColumn = hasStylePr(style, "lastCol"),
                    band1 = hasStylePr(style, "band1Horz") || hasStylePr(style, "band1Vert"),
                    band2 = hasStylePr(style, "band2Horz") || hasStylePr(style, "band2Vert")
                ),
                regions = regions,
                shading = shadingOf(tblPr?.wFirst("shd"))
            )
        }

        private fun hasStylePr(style: Element, type: String): Boolean =
            style.w("tblStylePr").any { it.wAttr("type") == type }
    }
}
