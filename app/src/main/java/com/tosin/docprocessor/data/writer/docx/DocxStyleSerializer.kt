package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.LatentStylesDefinition
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/** Serializes a [StyleCatalogue] into the `word/styles.xml` part. */
object DocxStyleSerializer {

    private fun attr(value: String): String = XmlTextSanitizer.escapeAttribute(value)

    /**
     * Serializes the full catalogue in Word's expected order: docDefaults,
     * latent styles, Normal, headings, remaining paragraph styles, character
     * styles and table styles.
     */
    fun serializeStyles(catalogue: StyleCatalogue): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")

        // 1. DocDefaults
        sb.append(serializeDocDefaults(catalogue.defaultParagraphStyle, catalogue.defaultTextStyle))

        // 2. LatentStyles
        if (catalogue.latentStyles.exceptions.isNotEmpty() || catalogue.latentStyles.count > 0) {
            sb.append(serializeLatentStyles(catalogue.latentStyles))
        }

        // 3. Paragraph styles
        val writtenParaStyles = mutableSetOf<String>()

        // Ensure "Normal" is written first if present or as fallback
        val normalStyle = catalogue.paragraphStyles["Normal"]
        if (normalStyle != null) {
            sb.append(serializeParagraphStyle("Normal", normalStyle, isDefault = true))
            writtenParaStyles.add("Normal")
        } else {
            sb.append("""<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>""")
            writtenParaStyles.add("Normal")
        }

        // Standard Headings 1..3 if not in catalogue
        for (i in 1..3) {
            val hId = "Heading$i"
            val existing = catalogue.paragraphStyles[hId]
            if (existing != null) {
                sb.append(serializeParagraphStyle(hId, existing))
                writtenParaStyles.add(hId)
            } else {
                sb.append("""<w:style w:type="paragraph" w:styleId="$hId"><w:name w:val="heading $i"/><w:pPr><w:outlineLvl w:val="${i - 1}"/></w:pPr></w:style>""")
                writtenParaStyles.add(hId)
            }
        }

        // Remaining paragraph styles
        catalogue.paragraphStyles.forEach { (id, style) ->
            if (writtenParaStyles.add(id)) {
                sb.append(serializeParagraphStyle(id, style))
            }
        }

        // 4. Character styles
        catalogue.textStyles.forEach { (id, style) ->
            sb.append(serializeCharacterStyle(id, style))
        }

        // 5. Table styles
        catalogue.tableStyles.forEach { (id, style) ->
            sb.append(serializeTableStyle(id, style))
        }

        sb.append("</w:styles>")
        return sb.toString()
    }

    /** Serializes `w:docDefaults` for the default paragraph and text styles. */
    fun serializeDocDefaults(defaultPara: ParagraphStyle, defaultText: TextStyle): String {
        val rPr = serializeRunProperties(defaultText)
        val pPr = serializeParagraphProperties(defaultPara)
        val rPrDefault = if (rPr.isNotEmpty()) "<w:rPrDefault><w:rPr>$rPr</w:rPr></w:rPrDefault>" else "<w:rPrDefault/>"
        val pPrDefault = if (pPr.isNotEmpty()) "<w:pPrDefault><w:pPr>$pPr</w:pPr></w:pPrDefault>" else "<w:pPrDefault/>"
        return "<w:docDefaults>$rPrDefault$pPrDefault</w:docDefaults>"
    }

    /** Serializes `w:latentStyles`, including exceptions sorted by name. */
    fun serializeLatentStyles(latent: LatentStylesDefinition): String {
        val sb = StringBuilder()
        sb.append("<w:latentStyles")
        sb.append(""" w:defLockedState="${if (latent.defLockedState) "1" else "0"}"""")
        sb.append(""" w:defUIPriority="${latent.defUIPriority}"""")
        sb.append(""" w:defSemiHidden="${if (latent.defSemiHidden) "1" else "0"}"""")
        sb.append(""" w:defUnhideWhenUsed="${if (latent.defUnhideWhenUsed) "1" else "0"}"""")
        sb.append(""" w:defQFormat="${if (latent.defQFormat) "1" else "0"}"""")
        sb.append(""" w:count="${latent.count.coerceAtLeast(latent.exceptions.size)}"""")
        sb.append(">")

        latent.exceptions.values.sortedBy { it.name }.forEach { ex ->
            sb.append("""<w:lsdException w:name="${attr(ex.name)}"""")
            ex.uiPriority?.let { sb.append(""" w:uiPriority="$it"""") }
            if (ex.semiHidden) sb.append(""" w:semiHidden="1"""")
            if (ex.unhideWhenUsed) sb.append(""" w:unhideWhenUsed="1"""")
            if (ex.qFormat) sb.append(""" w:qFormat="1"""")
            if (ex.locked) sb.append(""" w:locked="1"""")
            sb.append("/>")
        }

        sb.append("</w:latentStyles>")
        return sb.toString()
    }

    /** Serializes one paragraph style, optionally marked as the default. */
    fun serializeParagraphStyle(id: String, style: ParagraphStyle, isDefault: Boolean = false): String {
        val sb = StringBuilder()
        sb.append("""<w:style w:type="paragraph"""")
        if (isDefault) sb.append(""" w:default="1"""")
        sb.append(""" w:styleId="${attr(id)}">""")

        sb.append("""<w:name w:val="${attr(style.styleName ?: id)}"/>""")
        style.basedOn?.let { sb.append("""<w:basedOn w:val="${attr(it)}"/>""") }
        style.next?.let { sb.append("""<w:next w:val="${attr(it)}"/>""") }
        style.linkedStyleId?.let { sb.append("""<w:link w:val="${attr(it)}"/>""") }
        style.uiPriority?.let { sb.append("""<w:uiPriority w:val="$it"/>""") }
        if (style.qFormat == true) sb.append("<w:qFormat/>")

        val pPr = serializeParagraphProperties(style)
        if (pPr.isNotEmpty()) {
            sb.append("<w:pPr>$pPr</w:pPr>")
        }

        style.defaultRunStyle?.let { runStyle ->
            val rPr = serializeRunProperties(runStyle)
            if (rPr.isNotEmpty()) {
                sb.append("<w:rPr>$rPr</w:rPr>")
            }
        }

        sb.append("</w:style>")
        return sb.toString()
    }

    /** Serializes one character style. */
    fun serializeCharacterStyle(id: String, style: TextStyle): String {
        val sb = StringBuilder()
        sb.append("""<w:style w:type="character" w:styleId="${attr(id)}">""")
        sb.append("""<w:name w:val="${attr(style.characterStyleName ?: id)}"/>""")
        style.basedOn?.let { sb.append("""<w:basedOn w:val="${attr(it)}"/>""") }
        style.uiPriority?.let { sb.append("""<w:uiPriority w:val="$it"/>""") }
        if (style.qFormat == true) sb.append("<w:qFormat/>")

        val rPr = serializeRunProperties(style)
        if (rPr.isNotEmpty()) {
            sb.append("<w:rPr>$rPr</w:rPr>")
        }

        sb.append("</w:style>")
        return sb.toString()
    }

    /** Serializes one table style, its borders, shading and conditional regions. */
    fun serializeTableStyle(id: String, style: TableStyle): String {
        val sb = StringBuilder()
        sb.append("""<w:style w:type="table" w:styleId="${attr(id)}">""")
        sb.append("""<w:name w:val="${attr(style.styleName ?: id)}"/>""")
        style.basedOn?.let { sb.append("""<w:basedOn w:val="${attr(it)}"/>""") }
        style.uiPriority?.let { sb.append("""<w:uiPriority w:val="$it"/>""") }

        val tblPr = StringBuilder()
        if (style.borders.hasAny() || style.insideBorders?.hasAny() == true) {
            tblPr.append("<w:tblBorders>")
            style.borders.top?.let { tblPr.append(serializeBorder("top", it)) }
            style.borders.left?.let { tblPr.append(serializeBorder("left", it)) }
            style.borders.bottom?.let { tblPr.append(serializeBorder("bottom", it)) }
            style.borders.right?.let { tblPr.append(serializeBorder("right", it)) }
            style.insideBorders?.top?.let { tblPr.append(serializeBorder("insideH", it)) }
            style.insideBorders?.left?.let { tblPr.append(serializeBorder("insideV", it)) }
            tblPr.append("</w:tblBorders>")
        }
        style.shading?.fill?.let { fill ->
            val cleanFill = fill.removePrefix("#").uppercase()
            tblPr.append("""<w:shd w:val="clear" w:color="auto" w:fill="${attr(cleanFill)}"/>""")
        }
        if (tblPr.isNotEmpty()) {
            sb.append("<w:tblPr>$tblPr</w:tblPr>")
        }

        // Conditional regions
        style.regions.forEach { (region, regionStyle) ->
            val regionType = DocxStylePropertiesSerializer.regionToOoxml(region)
            if (regionType != null) {
                sb.append("""<w:tblStylePr w:type="$regionType">""")
                val regTblPr = StringBuilder()
                regionStyle.shading?.fill?.let { fill ->
                    val cleanFill = fill.removePrefix("#").uppercase()
                    regTblPr.append("""<w:shd w:val="clear" w:color="auto" w:fill="${attr(cleanFill)}"/>""")
                }
                if (regionStyle.borders.hasAny()) {
                    regTblPr.append("<w:tblBorders>")
                    regionStyle.borders.top?.let { regTblPr.append(serializeBorder("top", it)) }
                    regionStyle.borders.left?.let { regTblPr.append(serializeBorder("left", it)) }
                    regionStyle.borders.bottom?.let { regTblPr.append(serializeBorder("bottom", it)) }
                    regionStyle.borders.right?.let { regTblPr.append(serializeBorder("right", it)) }
                    regTblPr.append("</w:tblBorders>")
                }
                if (regTblPr.isNotEmpty()) {
                    sb.append("<w:tblPr>$regTblPr</w:tblPr>")
                }
                regionStyle.runStyle?.let { rStyle ->
                    val rPr = serializeRunProperties(rStyle)
                    if (rPr.isNotEmpty()) sb.append("<w:rPr>$rPr</w:rPr>")
                }
                regionStyle.paragraphStyle?.let { pStyle ->
                    val pPr = serializeParagraphProperties(pStyle)
                    if (pPr.isNotEmpty()) sb.append("<w:pPr>$pPr</w:pPr>")
                }
                sb.append("</w:tblStylePr>")
            }
        }

        sb.append("</w:style>")
        return sb.toString()
    }

    /** Serializes a border side; delegated to [DocxStylePropertiesSerializer]. */
    private fun serializeBorder(side: String, border: Border) =
        DocxStylePropertiesSerializer.serializeBorder(side, border)

    /** Serializes a paragraph style's `w:pPr` contents. */
    fun serializeParagraphProperties(style: ParagraphStyle): String =
        DocxStylePropertiesSerializer.serializeParagraphProperties(style)

    /** Serializes a text style's `w:rPr` contents. */
    fun serializeRunProperties(style: TextStyle): String =
        DocxStylePropertiesSerializer.serializeRunProperties(style)
}
