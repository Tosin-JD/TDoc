package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.DropCap
import com.tosin.docprocessor.domain.document.model.Units
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Reads the legacy DOCX style catalogue and resolves paragraph formatting from
 * a named style plus direct `w:pPr` overrides.
 */
internal class DocxStyleParser {

    /** Builds the style-id → [ParagraphStyle] catalogue from `word/styles.xml`. */
    fun parseStyles(stylesDocument: Document?): Map<String, ParagraphStyle> {
        if (stylesDocument == null) return emptyMap()
        return stylesDocument.documentElement
            .descendants("style")
            .mapNotNull { style ->
                val styleId = style.attribute("styleId") ?: return@mapNotNull null
                val name = style.firstChild("name")?.attribute("val")
                val paragraphProperties = style.firstChild("pPr")
                val headingLevel = paragraphProperties?.firstChild("outlineLvl")?.attribute("val")?.toIntOrNull()?.plus(1)
                    ?: extractHeadingLevel(styleId, name)

                styleId to ParagraphStyle(
                    styleId = styleId,
                    styleName = name,
                    alignment = parseAlignment(paragraphProperties?.firstChild("jc")?.attribute("val")),
                    indentation = ParagraphIndentation(
                        left = paragraphProperties?.firstChild("ind")?.attribute("left")?.toIntOrNull()?.takeIf { it > 0 },
                        right = paragraphProperties?.firstChild("ind")?.attribute("right")?.toIntOrNull()?.takeIf { it > 0 },
                        firstLine = paragraphProperties?.firstChild("ind")?.attribute("firstLine")?.toIntOrNull()?.takeIf { it > 0 },
                        hanging = paragraphProperties?.firstChild("ind")?.attribute("hanging")?.toIntOrNull()?.takeIf { it > 0 }
                    ),
                    spacing = ParagraphSpacing(
                        before = paragraphProperties?.firstChild("spacing")?.attribute("before")?.toIntOrNull()?.takeIf { it > 0 },
                        after = paragraphProperties?.firstChild("spacing")?.attribute("after")?.toIntOrNull()?.takeIf { it > 0 },
                        line = paragraphProperties?.firstChild("spacing")?.attribute("line")?.toIntOrNull()?.takeIf { it > 0 },
                        lineRule = parseLineSpacingRule(paragraphProperties?.firstChild("spacing")?.attribute("lineRule"))
                    ),
                    outlineLevel = headingLevel?.minus(1),
                    isHeading = headingLevel != null,
                    headingLevel = headingLevel,
                    dropCap = parseDropCap(paragraphProperties?.firstChild("framePr"))
                )
            }
            .toMap()
    }

    /** Applies direct paragraph formatting on top of the referenced named style. */
    fun resolveParagraphStyle(
        paragraph: Element,
        styles: Map<String, ParagraphStyle>
    ): ParagraphStyle {
        val properties = paragraph.firstChild("pPr")
        val styleId = properties?.firstChild("pStyle")?.attribute("val")
        val baseStyle = styles[styleId] ?: ParagraphStyle(styleId = styleId)
        val directAlignment = parseAlignment(properties?.firstChild("jc")?.attribute("val"))
        val directHeadingLevel = properties?.firstChild("outlineLvl")?.attribute("val")?.toIntOrNull()?.plus(1)
        val directIndentation = properties?.firstChild("ind")
        val directSpacing = properties?.firstChild("spacing")

        return baseStyle.copy(
            alignment = if (directAlignment != ParagraphAlignment.START || baseStyle.alignment == ParagraphAlignment.START) {
                directAlignment
            } else {
                baseStyle.alignment
            },
            indentation = baseStyle.indentation.copy(
                left = directIndentation?.attribute("left")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: directIndentation?.attribute("start")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.indentation.left,
                right = directIndentation?.attribute("right")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: directIndentation?.attribute("end")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.indentation.right,
                firstLine = directIndentation?.attribute("firstLine")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.indentation.firstLine,
                hanging = directIndentation?.attribute("hanging")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.indentation.hanging
            ),
            spacing = baseStyle.spacing.copy(
                before = directSpacing?.attribute("before")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.spacing.before,
                after = directSpacing?.attribute("after")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.spacing.after,
                line = directSpacing?.attribute("line")?.toIntOrNull()?.takeIf { it > 0 }
                    ?: baseStyle.spacing.line,
                lineRule = parseLineSpacingRule(directSpacing?.attribute("lineRule"))
                    ?: baseStyle.spacing.lineRule
            ),
            headingLevel = directHeadingLevel ?: baseStyle.headingLevel,
            isHeading = directHeadingLevel != null || baseStyle.isHeading,
            dropCap = parseDropCap(properties?.firstChild("framePr")) ?: baseStyle.dropCap
        )
    }

    private fun parseDropCap(framePr: Element?): DropCap? {
        if (framePr == null) return null
        val kind = framePr.attribute("dropCap")?.lowercase() ?: return null
        if (kind != "drop" && kind != "margin") return null
        val lines = framePr.attribute("lines")?.toIntOrNull()?.coerceIn(1, 20) ?: 3
        val distancePoints = Units.twipsToPoints(
            framePr.attribute("distance")?.toIntOrNull()?.takeIf { it >= 0 }
        )
        return DropCap(
            lines = lines,
            distancePoints = distancePoints,
            kind = kind
        )
    }

    /** Maps an OOXML `w:lineRule` token to its line-spacing interpretation. */
    fun parseLineSpacingRule(value: String?): LineSpacingRule? = when (value?.lowercase()) {
        "auto" -> LineSpacingRule.AUTO
        "exact" -> LineSpacingRule.EXACT
        "atleast" -> LineSpacingRule.AT_LEAST
        else -> null
    }

    /** Fallback heading detection for styles without an explicit outline level. */
    fun extractHeadingLevel(styleId: String?, styleName: String?): Int? {
        val probe = listOfNotNull(styleId, styleName)
            .joinToString(" ")
            .lowercase()
        val match = Regex("heading\\s*([1-9])").find(probe) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    /** Maps an OOXML `w:jc` token to a paragraph alignment. */
    fun parseAlignment(value: String?): ParagraphAlignment =
        when (value?.lowercase()) {
            "right", "end" -> ParagraphAlignment.END
            "center" -> ParagraphAlignment.CENTER
            "both", "justify" -> ParagraphAlignment.JUSTIFIED
            "distribute" -> ParagraphAlignment.DISTRIBUTED
            else -> ParagraphAlignment.START
        }
}
