package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.typography.FontSizePolicy

internal class DocxNumberingLevelFactory {

    fun synthesizedMarker(list: BlockNode.ListBlock): ListMarker {
        val ordered = list.kind != ListKind.UNORDERED
        val first = list.style.levels[0]
        val format =
            first?.format ?: if (ordered) ListNumberFormat.DECIMAL.storageName else ListNumberFormat.BULLET.storageName
        val isLegal = first?.isLegal == true
        val levelText = first?.levelText
            ?: if (!ListNumberFormat.fromName(format).isOrdered) {
                first?.bulletChar ?: DocxXmlSupport.DEFAULT_BULLETS.first()
            } else if (isLegal) {
                "%1."
            } else {
                "%1."
            }
        return ListMarker(
            text = null,
            level = 0,
            ordered = ordered,
            numId = list.style.styleId,
            format = format,
            levelText = levelText,
            startOverride = first?.start,
            bulletFont = first?.bulletFont,
            bulletSizePoints = null,
            templateId = null,
            isLegal = isLegal,
            isCheckbox = false,
            isChecked = false,
            restart = false,
            continueFromListId = null,
            suffix = "."
        )
    }

    fun signatureOf(marker: ListMarker): DocxListSignature {
        val format = DocxXmlSupport.normalizedFormat(marker)
        val levelText = if (marker.isCheckbox) DocxXmlSupport.checkboxGlyph(marker) else marker.levelText
        return DocxListSignature(
            format = format,
            levelText = levelText,
            start = marker.startOverride ?: 1,
            bulletFont = marker.bulletFont,
            bulletSize = marker.bulletSizePoints?.let { FontSizePolicy.toDocxHalfPoints(it.toDouble()) },
            isLegal = marker.isLegal,
            suffix = marker.suffix
        )
    }

    fun levelsFor(
        signature: DocxListSignature,
        markers: List<ListMarker>,
        baseStarts: Map<Int, Int> = emptyMap()
    ): List<DocxListLevel> =
        (0 until DocxXmlSupport.ListTemplateLevels).map { ilvl ->
            val marker = markers.firstOrNull {
                it.level.coerceIn(0, DocxXmlSupport.ListTemplateLevels - 1) == ilvl
            }
            val format = marker?.let(DocxXmlSupport::normalizedFormat) ?: signature.format
            val isLegal = marker?.isLegal ?: signature.isLegal
            val suffix = marker?.suffix ?: signature.suffix
            val levelText = when {
                marker != null && marker.isCheckbox -> DocxXmlSupport.checkboxGlyph(marker)
                marker?.levelText != null -> marker.levelText!!
                format == ListNumberFormat.BULLET.storageName ->
                    DocxXmlSupport.DEFAULT_BULLETS[ilvl % DocxXmlSupport.DEFAULT_BULLETS.size]

                isLegal -> (1..(ilvl + 1)).joinToString(".") { "%$it" } + suffix
                else -> "%${ilvl + 1}$suffix"
            }
            DocxListLevel(
                ilvl = ilvl,
                format = format,
                levelText = levelText,
                start = baseStarts[ilvl]
                    ?: marker?.startOverride
                    ?: if (ilvl == 0) signature.start else 1,
                bulletFont = marker?.bulletFont ?: signature.bulletFont,
                bulletSize = marker?.bulletSizePoints?.let { FontSizePolicy.toDocxHalfPoints(it.toDouble()) }
                    ?: signature.bulletSize,
                isLegal = isLegal,
                suffix = suffix
            )
        }

    fun levelXml(level: DocxListLevel, includeStart: Boolean = true): String = buildString {
        append("<w:lvl w:ilvl=\"${level.ilvl}\">")
        if (includeStart) append("<w:start w:val=\"${level.start}\"/>")
        append("<w:numFmt w:val=\"${DocxXmlSupport.attr(level.format)}\"/>")
        if (level.isLegal) append("<w:isLgl/>")
        // Punctuation belongs in w:lvlText; w:suff only accepts OOXML spacing values.
        append("<w:suff w:val=\"${DocxXmlSupport.suffixValue(level.suffix)}\"/>")
        append("<w:lvlText w:val=\"${DocxXmlSupport.attr(level.levelText)}\"/>")
        append("<w:pPr><w:ind w:left=\"${720 * (level.ilvl + 1)}\" w:hanging=\"360\"/></w:pPr>")
        if (level.bulletFont != null || level.bulletSize != null) {
            append("<w:rPr>")
            level.bulletFont?.let {
                append("<w:rFonts w:ascii=\"${DocxXmlSupport.attr(it)}\" w:hAnsi=\"${DocxXmlSupport.attr(it)}\" w:cs=\"${DocxXmlSupport.attr(it)}\"/>")
            }
            level.bulletSize?.let { append("<w:sz w:val=\"$it\"/>") }
            append("</w:rPr>")
        }
        append("</w:lvl>")
    }
}
