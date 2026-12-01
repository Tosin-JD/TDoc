package com.tosin.docprocessor.data.parser.docx.resolve

import com.tosin.docprocessor.data.parser.common.ListMarkerFormatter
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel
import com.tosin.docprocessor.domain.document.model.style.ListNumberingTemplates
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Immutable resolver for `word/numbering.xml`. A fresh instance is built per
 * import, so numbering never leaks between documents.
 */
class DocxNumberingResolver private constructor(
    private val abstractNums: Map<String, AbstractNumDef>,
    private val numInstances: Map<String, NumInstanceDef>,
    private val styleLinks: Map<String, String>
) {

    /** Resolved level definition, including `w:lvlOverride` values. */
    fun resolve(numId: String?, ilvl: Int): ListLevel? {
        val instance = numId?.let(numInstances::get) ?: return null
        val abstract = abstractNums[instance.abstractNumId] ?: return null
        val base = abstract.levels[ilvl] ?: return null
        val override = instance.levelOverrides[ilvl] ?: return base
        val overridden = override.level?.let { base.mergeLevelOverride(it) } ?: base
        return if (override.start != null) overridden.copy(start = override.start) else overridden
    }

    /** True when the instance explicitly restarts this level (`w:lvlOverride`). */
    fun hasStartOverride(numId: String?, ilvl: Int): Boolean =
        numId?.let(numInstances::get)?.levelOverrides?.get(ilvl)?.explicitStart == true

    /** Explicit `w:startOverride` / override `w:start`, when present. */
    fun startOverride(numId: String?, ilvl: Int): Int? =
        numId?.let(numInstances::get)?.levelOverrides?.get(ilvl)?.takeIf { it.explicitStart }?.start

    /**
     * Last `numId` declared before [numId] that shares its `w:abstractNumId`.
     * Deterministic (document declaration order); used as `continueFromListId`
     * when the current instance has no explicit start override.
     */
    fun previousNumIdWithSameAbstract(numId: String?): String? {
        val target = numId?.let(numInstances::get) ?: return null
        var previous: String? = null
        for (instance in numInstances.values) {
            if (instance.id == target.id) break
            if (instance.abstractNumId == target.abstractNumId) previous = instance.id
        }
        return previous
    }

    /** `(isCheckbox, isChecked)` derived from glyph or `w14:checkbox` metadata. */
    fun checkboxState(numId: String?, ilvl: Int): Pair<Boolean, Boolean> {
        val state = resolve(numId, ilvl)?.let { level ->
            ListNumberingTemplates.checkboxState(level.bulletChar ?: level.levelText)
        }
        if (state != null) return state
        val instance = numId?.let(numInstances::get) ?: return false to false
        return abstractNums[instance.abstractNumId]?.checkbox?.get(ilvl) ?: (false to false)
    }

    /**
     * Returns the numId linked to a paragraph style, if the link really points
     * at a declared numbering instance. `DocxStyleResolver.styleLinks()` may
     * contain style-to-style links, so validate before using the value as an id.
     */
    fun numIdForStyle(styleId: String?): String? =
        styleId?.let(styleLinks::get)?.takeIf(numInstances::containsKey)

    fun isOrdered(numId: String?, ilvl: Int): Boolean {
        val format = resolve(numId, ilvl)?.format?.lowercase()
        return format != null && format != "bullet" && format != "none"
    }

    fun kind(numId: String?, ilvl: Int): ListKind =
        if (isOrdered(numId, ilvl)) ListKind.ORDERED else ListKind.UNORDERED

    /**
     * Renders a best-effort list marker label for the given level.
     *
     * @param number 1-based sequence index of the item within its level; the
     *        level's start value is applied here so callers can pass a plain
     *        per-level counter from [com.tosin.docprocessor.data.parser.common.ListNumberingState].
     */
    fun marker(numId: String?, ilvl: Int, number: Int): String? {
        val level = resolve(numId, ilvl) ?: return null
        val format = ListMarkerFormatter.parseFormat(level.format)
        if (format == ListMarkerFormatter.NumberFormat.BULLET ||
            format == ListMarkerFormatter.NumberFormat.NONE
        ) {
            return level.bulletChar ?: level.levelText?.takeIf { it.length <= 2 }
        }
        val value = (level.start ?: 1) + (number - 1)
        val template = level.levelText ?: "%${ilvl + 1}."
        // Legal text has every %1..%n placeholder; substitute all of them so the
        // initial projection is readable (the editor policy re-renders with real
        // ancestor counters).
        if (level.isLegal) {
            var out = template
            for (placeholder in 1..(ilvl + 1).coerceAtMost(9)) {
                val body = ListMarkerFormatter.formatNumber(
                    if (placeholder == ilvl + 1) value else 1,
                    format
                )
                out = out.replace("%$placeholder", body)
            }
            return out.trim()
        }
        return ListMarkerFormatter.render(
            template = template,
            value = value,
            format = format,
            levelNumber = ilvl + 1
        )
    }

    private data class AbstractNumDef(
        val id: String,
        val levels: Map<Int, ListLevel>,
        val checkbox: Map<Int, Pair<Boolean, Boolean>> = emptyMap()
    )

    private data class NumInstanceDef(
        val id: String,
        val abstractNumId: String,
        val levelOverrides: Map<Int, LevelOverride>
    )

    private data class LevelOverride(
        val start: Int? = null,
        val level: ListLevel? = null,
        /** Explicit `w:startOverride` or `w:lvl/w:start`: an authored restart. */
        val explicitStart: Boolean = false
    )

    private fun ListLevel.mergeLevelOverride(override: ListLevel): ListLevel = ListLevel(
        level = level,
        format = override.format ?: format,
        levelText = override.levelText ?: levelText,
        start = override.start ?: start,
        indentPoints = override.indentPoints ?: indentPoints,
        indentHangingPoints = override.indentHangingPoints ?: indentHangingPoints,
        bulletFont = override.bulletFont ?: bulletFont,
        bulletChar = override.bulletChar ?: bulletChar,
        isLegal = isLegal || override.isLegal,
        bulletSizePoints = override.bulletSizePoints ?: bulletSizePoints,
        suffix = override.suffix ?: suffix,
        markerColor = override.markerColor ?: markerColor,
        markerBold = override.markerBold ?: markerBold,
        markerItalic = override.markerItalic ?: markerItalic
    )

    companion object {
        private const val W14 = "http://schemas.microsoft.com/office/word/2010/wordml"

        fun parse(document: Document?): DocxNumberingResolver {
            if (document == null) return DocxNumberingResolver(emptyMap(), emptyMap(), emptyMap())
            val root = document.documentElement ?: return DocxNumberingResolver(emptyMap(), emptyMap(), emptyMap())

            val abstractNums = linkedMapOf<String, AbstractNumDef>()
            root.w("abstractNum").forEach { absNum ->
                val id = absNum.wAttr("abstractNumId") ?: return@forEach
                val levels = linkedMapOf<Int, ListLevel>()
                val checkbox = linkedMapOf<Int, Pair<Boolean, Boolean>>()
                absNum.w("lvl").forEach { lvl ->
                    val ilvl = lvl.wAttr("ilvl")?.toIntOrNull() ?: return@forEach
                    levels[ilvl] = parseLevel(ilvl, lvl)
                    checkbox[ilvl] = parseCheckboxState(lvl, levels[ilvl]!!)
                }
                abstractNums[id] = AbstractNumDef(id, levels, checkbox)
            }

            val numInstances = linkedMapOf<String, NumInstanceDef>()
            root.w("num").forEach { num ->
                val id = num.wAttr("numId") ?: return@forEach
                val abstractId = num.wFirst("abstractNumId")?.wAttr("val") ?: return@forEach
                val overrides = linkedMapOf<Int, LevelOverride>()
                num.w("lvlOverride").forEach { override ->
                    val ilvl = override.wAttr("ilvl")?.toIntOrNull() ?: return@forEach
                    val lvl = override.wFirst("lvl")
                    val explicitStartOverride = override.wFirst("startOverride")?.wAttr("val")?.toIntOrNull()
                    val lvlStart = lvl?.wFirst("start")?.wAttr("val")?.toIntOrNull()
                    overrides[ilvl] = LevelOverride(
                        start = explicitStartOverride ?: lvlStart,
                        level = lvl?.let { parseLevel(ilvl, it) },
                        explicitStart = explicitStartOverride != null || lvlStart != null
                    )
                }
                numInstances[id] = NumInstanceDef(id, abstractId, overrides)
            }

            val styleLinks = linkedMapOf<String, String>()
            // Styles with numbering are parsed by the style resolver; here we scan
            // style-based numbering defined directly in numbering.xml is not a thing,
            // so links are supplied by the style resolver via [withStyleLinks].
            return DocxNumberingResolver(abstractNums, numInstances, styleLinks)
        }

        private fun parseLevel(ilvl: Int, lvl: Element): ListLevel {
            val numFmt = lvl.wFirst("numFmt")?.wAttr("val")
            val authoredText = lvl.wFirst("lvlText")?.wAttr("val")
            val start = lvl.wFirst("start")?.wAttr("val")?.toIntOrNull()
            val ind = lvl.wFirst("pPr")?.wFirst("ind")
            val left = ind?.wAttr("start")?.toIntOrNull() ?: ind?.wAttr("left")?.toIntOrNull()
            val hanging = ind?.wAttr("hanging")?.toIntOrNull() ?: ind?.wAttr("firstLine")?.toIntOrNull()
            val rPr = lvl.wFirst("rPr")
            val bulletFont = rPr?.firstNs(Ns.W, "rFonts")?.wAttr("ascii")
                ?: rPr?.wFirst("rFonts")?.wAttr("ascii")
            val bulletSizePoints = rPr?.wFirst("sz")?.wAttr("val")?.toIntOrNull()?.div(2.0)
            // WF-S2: marker run properties (`w:color`/`w:b`/`w:i`).
            val markerColor = rPr?.wFirst("color")?.wAttr("val")
                ?.takeUnless { it.equals("auto", ignoreCase = true) }
            val markerBold =
                rPr?.wFirst("b")?.let { it.wAttr("val")?.let { v -> v != "0" && !v.equals("false", true) } ?: true }
            val markerItalic =
                rPr?.wFirst("i")?.let { it.wAttr("val")?.let { v -> v != "0" && !v.equals("false", true) } ?: true }

            // `w:isLgl` requires every ancestor placeholder to be substituted.
            val isLegal = lvl.wFirst("isLgl") != null || ListNumberingTemplates.isLegalText(authoredText)
            val levelText = if (isLegal) {
                ListNumberingTemplates.legalLevelText(authoredText, ilvl)
            } else authoredText
            val suffix = ListNumberingTemplates.suffix(levelText, numFmt)
            val glyph = BulletGlyphMapper.normalize(levelText, bulletFont)
            val bulletChar = glyph?.takeIf {
                ListNumberingTemplates.checkboxState(it) != null || BULLET_PATTERN.matches(it)
            }
            return ListLevel(
                level = ilvl,
                format = numFmt,
                levelText = levelText,
                start = start,
                indentPoints = Units.twipsToPoints(left),
                indentHangingPoints = Units.twipsToPoints(hanging),
                bulletFont = bulletFont,
                bulletChar = bulletChar,
                isLegal = isLegal,
                bulletSizePoints = bulletSizePoints,
                suffix = suffix,
                markerColor = markerColor,
                markerBold = markerBold,
                markerItalic = markerItalic
            )
        }


        private fun parseCheckboxState(lvl: Element, level: ListLevel): Pair<Boolean, Boolean> {
            ListNumberingTemplates.checkboxState(level.bulletChar ?: level.levelText)?.let { return it }
            val checkbox = lvl.descendantsNs(W14, "checkbox").firstOrNull()
                ?: lvl.descendantsNs(Ns.W, "sdt").firstOrNull { node ->
                    node.descendantsNs(W14, "checkbox").isNotEmpty() ||
                            node.descendantsNs(Ns.W, "tag").any { tag ->
                                tag.wAttr("val")?.contains("checkbox", ignoreCase = true) == true
                            }
                }?.descendantsNs(W14, "checkbox")?.firstOrNull()
            if (checkbox != null) {
                val checked = checkbox.attrNs(W14, "checked")?.equals("1", ignoreCase = true) == true ||
                        checkbox.attrNs(W14, "checked")?.equals("true", ignoreCase = true) == true
                return true to checked
            }
            return false to false
        }

        private val BULLET_PATTERN = Regex("""^[•◦▪‣·o\-\*☐☑□☒]$""")
    }

    fun withStyleLinks(links: Map<String, String>): DocxNumberingResolver =
        DocxNumberingResolver(abstractNums, numInstances, links)

    fun asListStyle(styleId: String?, numId: String?): ListStyle {
        val levels = linkedMapOf<Int, ListLevel>()
        if (numId != null) {
            val instance = numInstances[numId]
            val abstract = instance?.let { abstractNums[it.abstractNumId] }
            abstract?.levels?.keys?.forEach { level ->
                levels[level] = resolve(numId, level) ?: abstract.levels[level]!!
            }
        }
        val kind = if (numId != null) kind(numId, 0) else ListKind.UNORDERED
        return ListStyle(styleId = styleId, levels = levels, kind = kind)
    }
}
