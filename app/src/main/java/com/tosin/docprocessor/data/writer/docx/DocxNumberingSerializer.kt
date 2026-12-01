package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel

internal class DocxNumberingSerializer(
    private val levels: DocxNumberingLevelFactory = DocxNumberingLevelFactory()
) {

    /**
     * Emits a real multilevel numbering part derived from the document's
     * [com.tosin.docprocessor.domain.document.model.ListMarker] metadata.
     * Abstract definitions are shared by lists with the same template
     * signature; each distinct list identity gets its own
     * `w:num` instance so restarts and continuations survive the round trip.
     */
    fun emit(document: ParsedDocument): String {
        val plan = DocxNumberingPlanBuilder(levels).build(document)
        val abstractXml = plan.abstracts.joinToString("") { abstract ->
            val levelsXml = abstract.levels.joinToString("") { levels.levelXml(it) }
            """<w:abstractNum w:abstractNumId="${abstract.id}"><w:multiLevelType w:val="multilevel"/>$levelsXml</w:abstractNum>"""
        }
        val numXml = plan.nums.joinToString("") { num ->
            val overrides = num.overrides.joinToString("") { override ->
                val start = override.startOverride
                    ?.let { """<w:startOverride w:val="$it"/>""" }.orEmpty()
                val level = override.level?.let { levels.levelXml(it, includeStart = false) }.orEmpty()
                """<w:lvlOverride w:ilvl="${override.ilvl}">$start$level</w:lvlOverride>"""
            }
            """<w:num w:numId="${DocxXmlSupport.attr(num.id)}"><w:abstractNumId w:val="${num.abstractId}"/>$overrides</w:num>"""
        }

        val customAbstractXml = StringBuilder()
        val customNumXml = StringBuilder()
        var nextAbstractId = (plan.abstracts.maxOfOrNull { it.id } ?: 0) + 1
        var nextNumId = (plan.nums.mapNotNull { it.id.toIntOrNull() }.maxOrNull() ?: 0) + 1

        document.styles.listStyles.values.forEach { customList ->
            val absId = nextAbstractId++
            val numId = nextNumId++
            customAbstractXml.append("""<w:abstractNum w:abstractNumId="$absId"><w:multiLevelType w:val="multilevel"/>""")
            val customLevels = if (customList.levels.isNotEmpty()) customList.levels else {
                (0..8).associateWith { lvl ->
                    ListLevel(
                        level = lvl,
                        format = if (customList.kind == ListKind.ORDERED) "decimal" else "bullet",
                        levelText = if (customList.kind == ListKind.ORDERED) "%${lvl + 1}." else "•",
                        start = 1,
                        indentPoints = (lvl + 1) * 36.0
                    )
                }
            }
            customLevels.toSortedMap().forEach { (ilvl, lvl) ->
                customAbstractXml.append("<w:lvl w:ilvl=\"$ilvl\">")
                customAbstractXml.append("<w:start w:val=\"${lvl.start ?: 1}\"/>")
                customAbstractXml.append("<w:numFmt w:val=\"${DocxXmlSupport.attr(lvl.format ?: "decimal")}\"/>")
                if (lvl.isLegal) customAbstractXml.append("<w:isLgl/>")
                customAbstractXml.append(
                    "<w:lvlText w:val=\"${DocxXmlSupport.attr(lvl.levelText ?: "%${ilvl + 1}.")}\"/>"
                )
                val leftTwips = ((lvl.indentPoints ?: ((ilvl + 1) * 36.0)) * 20).toInt()
                customAbstractXml.append("<w:pPr><w:ind w:left=\"$leftTwips\" w:hanging=\"360\"/></w:pPr>")
                if (lvl.bulletFont != null) {
                    customAbstractXml.append(
                        """<w:rPr><w:rFonts w:ascii="${DocxXmlSupport.attr(lvl.bulletFont)}" w:hAnsi="${
                            DocxXmlSupport.attr(
                                lvl.bulletFont
                            )
                        }" w:cs="${
                            DocxXmlSupport.attr(
                                lvl.bulletFont
                            )
                        }"/></w:rPr>"""
                    )
                }
                customAbstractXml.append("</w:lvl>")
            }
            customAbstractXml.append("</w:abstractNum>")
            customNumXml.append("""<w:num w:numId="$numId"><w:abstractNumId w:val="$absId"/></w:num>""")
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              $abstractXml$customAbstractXml$numXml$customNumXml
            </w:numbering>"""
    }
}
