package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.docx.resolve.BulletGlyphMapper
import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.domain.document.model.style.ListNumberingTemplates
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Legacy (flat `DocumentElement`) numbering projection. Mirrors the metadata
 * produced by the rich [com.tosin.docprocessor.data.parser.docx.resolve.DocxNumberingResolver]
 * so both import paths feed the same editing model.
 */
class DocxNumberingParser {

    data class NumberingLevel(
        val ilvl: Int,
        val format: String? = null,
        val levelText: String? = null,
        val bulletFont: String? = null,
        /** Authored `w:start` or `w:startOverride` for this level. */
        val startOverride: Int? = null,
        val isLegal: Boolean = false,
        val restart: Boolean = false,
        val bulletSizePoints: Float? = null,
        val templateId: String? = null,
        val suffix: String = ".",
        val isCheckbox: Boolean = false,
        val isChecked: Boolean = false
    )

    data class AbstractNum(
        val id: String,
        val levels: Map<Int, NumberingLevel>
    )

    data class NumInstance(
        val id: String,
        val abstractNumId: String,
        val levelOverrides: Map<Int, NumberingLevel> = emptyMap()
    )

    private val abstractNums = mutableMapOf<String, AbstractNum>()
    private val numInstances = linkedMapOf<String, NumInstance>()
    private val itemCounters = mutableMapOf<Pair<String, Int>, Int>()

    fun parse(document: Document?) {
        abstractNums.clear()
        numInstances.clear()
        itemCounters.clear()
        if (document == null) return
        val root = document.documentElement

        root.children("abstractNum").forEach { absNum ->
            val id = absNum.attribute("abstractNumId") ?: return@forEach
            val levels = mutableMapOf<Int, NumberingLevel>()
            absNum.children("lvl").forEach { lvl ->
                val ilvl = lvl.attribute("ilvl")?.toIntOrNull() ?: return@forEach
                levels[ilvl] = parseLevel(ilvl, lvl)
            }
            abstractNums[id] = AbstractNum(id, levels)
        }

        root.children("num").forEach { num ->
            val id = num.attribute("numId") ?: return@forEach
            val abstractNumId = num.firstChild("abstractNumId")?.attribute("val") ?: return@forEach
            val base = abstractNums[abstractNumId]?.levels.orEmpty()
            val overrides = linkedMapOf<Int, NumberingLevel>()
            num.children("lvlOverride").forEach { override ->
                val ilvl = override.attribute("ilvl")?.toIntOrNull() ?: return@forEach
                val lvl = override.firstChild("lvl")
                val explicitStart = override.firstChild("startOverride")?.attribute("val")?.toIntOrNull()
                val lvlStart = lvl?.firstChild("start")?.attribute("val")?.toIntOrNull()
                val start = explicitStart ?: lvlStart
                val overridden = if (lvl != null) parseLevel(ilvl, lvl) else base[ilvl]
                if (overridden != null || start != null) {
                    overrides[ilvl] = (overridden ?: NumberingLevel(ilvl)).copy(
                        ilvl = ilvl,
                        startOverride = start ?: overridden?.startOverride,
                        restart = start != null
                    )
                }
            }
            numInstances[id] = NumInstance(id, abstractNumId, overrides)
        }
    }

    fun getListInfo(numId: String?, ilvl: String?): ListInfo? {
        val nId = numId ?: return null
        val level = ilvl?.toIntOrNull() ?: 0
        val instance = numInstances[nId] ?: return null
        val abstractNum = abstractNums[instance.abstractNumId] ?: return null
        val resolved = instance.levelOverrides[level] ?: abstractNum.levels[level] ?: return null
        val format = resolved.format ?: "decimal"
        val isLegal = resolved.isLegal || ListNumberingTemplates.isLegalText(resolved.levelText)
        val isCheckbox = resolved.isCheckbox
        val key = nId to level
        val sequence = (itemCounters[key] ?: 0) + 1
        itemCounters[key] = sequence
        // A list-level override restarts the list, not every item in it.
        val restart = resolved.restart && sequence == 1
        return ListInfo(
            level = level,
            format = format,
            levelText = resolved.levelText,
            startOverride = resolved.startOverride,
            bulletFont = resolved.bulletFont,
            listId = nId,
            templateId = resolved.templateId
                ?: ListNumberingTemplates.templateId(format, isLegal, isCheckbox),
            isLegal = isLegal,
            isCheckbox = isCheckbox,
            isChecked = resolved.isChecked,
            restart = restart,
            continueFromListId = if (!restart) previousSameAbstract(nId) else null,
            suffix = resolved.suffix,
            bulletSizePoints = resolved.bulletSizePoints
        )
    }

    /** Deterministic declaration-order predecessor sharing the same template. */
    private fun previousSameAbstract(numId: String?): String? {
        val target = numInstances[numId ?: return null] ?: return null
        var previous: String? = null
        for (instance in numInstances.values) {
            if (instance.id == target.id) break
            if (instance.abstractNumId == target.abstractNumId) previous = instance.id
        }
        return previous
    }

    private fun parseLevel(ilvl: Int, lvl: Element): NumberingLevel {
        val format = lvl.firstChild("numFmt")?.attribute("val")
        val authoredText = lvl.firstChild("lvlText")?.attribute("val")
        val start = lvl.firstChild("start")?.attribute("val")?.toIntOrNull()
        val rPr = lvl.firstChild("rPr")
        val bulletFont = rPr?.firstChild("rFonts")?.attribute("ascii")
        val bulletSizePoints = rPr?.firstChild("sz")?.attribute("val")?.toIntOrNull()?.div(2f)

        val isLegal = lvl.firstChild("isLgl") != null || ListNumberingTemplates.isLegalText(authoredText)
        val levelText = if (isLegal) {
            ListNumberingTemplates.legalLevelText(authoredText, ilvl)
        } else authoredText
        val glyph = BulletGlyphMapper.normalize(levelText, bulletFont)
        val state = ListNumberingTemplates.checkboxState(glyph)
        return NumberingLevel(
            ilvl = ilvl,
            format = format,
            levelText = levelText,
            bulletFont = bulletFont,
            startOverride = start,
            isLegal = isLegal,
            bulletSizePoints = bulletSizePoints,
            templateId = ListNumberingTemplates.templateId(
                format ?: "decimal",
                isLegal,
                state?.first == true
            ),
            suffix = ListNumberingTemplates.suffix(levelText, format),
            isCheckbox = state?.first == true,
            isChecked = state?.second == true
        )
    }

}
