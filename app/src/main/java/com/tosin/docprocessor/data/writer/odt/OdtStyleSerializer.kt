package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/** Emits generated and catalogue paragraph/character style definitions. */
internal class OdtStyleSerializer(
    private val context: OdtSerializationContext,
    private val support: OdtXmlSupport
) {

    /** Fragment for `<office:styles>`; order is load-bearing for output fidelity. */
    fun definitions(document: ParsedDocument): String {
        val paragraphDefinitions = context.paragraphStyles.entries.joinToString("") { (style, name) ->
            """<style:style style:name="$name" style:family="paragraph"><style:paragraph-properties${
                paragraphProperties(style)
            }/>${paragraphTextProperties(style)}</style:style>"""
        }
        val catalogueParagraphs = document.styles.paragraphStyles.entries.joinToString("") { (id, style) ->
            val parentAttr = style.basedOn?.let { """ style:parent-style-name="${support.attr(it)}"""" }.orEmpty()
            val nextAttr = style.next?.let { """ style:next-style-name="${support.attr(it)}"""" }.orEmpty()
            val pProps = paragraphProperties(style)
            val tProps = paragraphTextProperties(style)
            """<style:style style:name="${support.attr(id)}" style:family="paragraph"$parentAttr$nextAttr><style:paragraph-properties$pProps/>$tProps</style:style>"""
        }
        val textDefinitions = context.textStyles.entries.joinToString("") { (style, name) ->
            """<style:style style:name="$name" style:family="text"><style:text-properties${
                generatedTextProperties(style)
            }/></style:style>"""
        }
        val catalogueTexts = document.styles.textStyles.entries.joinToString("") { (id, style) ->
            val parentAttr = style.basedOn?.let { """ style:parent-style-name="${support.attr(it)}"""" }.orEmpty()
            """<style:style style:name="${support.attr(id)}" style:family="text"$parentAttr><style:text-properties${
                catalogueTextProperties(style)
            }/></style:style>"""
        }
        return paragraphDefinitions + catalogueParagraphs + textDefinitions + catalogueTexts
    }

    private fun generatedTextProperties(style: TextStyle): String = buildString {
        style.fontSizePoints?.let { append(""" fo:font-size="${support.decimal(it)}pt"""") }
        style.color?.let { append(""" fo:color="#${support.attr(it.removePrefix("#"))}"""") }
        if (style.bold == true) append(""" fo:font-weight="bold"""")
        if (style.italic == true) append(""" fo:font-style="italic"""")
        if (style.underline != null) {
            val underlineStyle = when (style.underline) {
                UnderlineKind.NONE -> "none"
                UnderlineKind.SINGLE -> "solid"
                UnderlineKind.DOUBLE -> "double"
                UnderlineKind.DOTTED -> "dotted"
                UnderlineKind.DASHED -> "dash"
                UnderlineKind.WAVE -> "wave"
                UnderlineKind.WAVY_DOUBLE -> "double"
            }
            append(""" style:text-underline-style="$underlineStyle"""")
            style.underlineColor?.takeUnless { it.equals("auto", true) }
                ?.let { append(""" style:text-underline-color="${support.attr(it)}"""") }
        }
        if (style.strike == true || style.strikeKind != null) {
            val strikeStyle = when (style.strikeKind) {
                StrikeKind.DOUBLE -> "double"
                StrikeKind.WAVE -> "wave"
                else -> "solid"
            }
            append(""" style:text-line-through-style="$strikeStyle"""")
        }
        style.fontAscii?.let { append(""" fo:font-family="${support.attr(it)}"""") }
        style.fontEastAsia?.let { append(""" style:font-family-asian="${support.attr(it)}"""") }
        style.fontComplexScript?.let { append(""" style:font-family-complex="${support.attr(it)}"""") }
        when (style.verticalAlign) {
            VerticalAlign.SUPERSCRIPT -> append(""" style:text-position="super 58%"""")
            VerticalAlign.SUBSCRIPT -> append(""" style:text-position="sub 58%"""")
            else -> Unit
        }
        style.highlight?.let { append(""" style:text-background-color="${support.attr(it)}"""") }
    }

    private fun catalogueTextProperties(style: TextStyle): String = buildString {
        style.fontSizePoints?.let { append(""" fo:font-size="${support.decimal(it)}pt"""") }
        style.color?.let { append(""" fo:color="#${support.attr(it.removePrefix("#"))}"""") }
        if (style.bold == true) append(""" fo:font-weight="bold"""")
        if (style.italic == true) append(""" fo:font-style="italic"""")
        style.fontAscii?.let { append(""" fo:font-family="${support.attr(it)}"""") }
    }

    private fun paragraphProperties(style: ParagraphStyle): String = buildString {
        when (style.alignment) {
            TextAlignment.START -> append(""" fo:text-align="start"""")
            TextAlignment.END -> append(""" fo:text-align="end"""")
            TextAlignment.CENTER -> append(""" fo:text-align="center"""")
            TextAlignment.JUSTIFIED -> append(""" fo:text-align="justify"""")
            TextAlignment.DISTRIBUTED -> append(""" fo:text-align="justify""")
            null -> Unit
        }
        style.indentationStartPoints?.let { append(""" fo:margin-left="${support.decimal(it)}pt"""") }
        style.indentationEndPoints?.let { append(""" fo:margin-right="${support.decimal(it)}pt"""") }
        val indent = style.firstLineIndentPoints ?: style.hangingIndentPoints?.let { -it }
        indent?.let { append(""" fo:text-indent="${support.decimal(it)}pt"""") }
        style.spaceBeforePoints?.let { append(""" fo:margin-top="${support.decimal(it)}pt"""") }
        style.spaceAfterPoints?.let { append(""" fo:margin-bottom="${support.decimal(it)}pt"""") }
        style.lineSpacing?.let { spacing ->
            when (style.lineSpacingRule?.lowercase()) {
                "auto" -> append(""" fo:line-height="${support.decimal(spacing * 100.0)}%"""")
                "atleast" -> append(""" style:line-height-at-least="${support.decimal(spacing)}pt"""")
                else -> append(""" fo:line-height="${support.decimal(spacing)}pt"""")
            }
        }
        if (style.keepNext == true) append(""" fo:keep-with-next="always"""")
        if (style.keepLines == true) append(""" fo:keep-together="always"""")
        if (style.pageBreakBefore == true) append(""" fo:break-before="page"""")
        if (style.widowControl == false) append(""" fo:orphans="0" fo:widows="0"""") else if (style.widowControl == true) append(
            """ fo:orphans="2" fo:widows="2""""
        )
        if (style.contextualSpacing == true) append(""" style:contextual-spacing="true"""")
        if (style.beforeAutospacing == true) append(""" style:auto-space-before="true"""")
        if (style.afterAutospacing == true) append(""" style:auto-space-after="true"""")
        style.outlineLevel?.let { append(""" style:outline-level="${it + 1}"""") }
        style.hyphenationZonePoints?.let { append(""" style:hyphenation-zone="${support.decimal(it)}pt"""") }
        if (style.autoHyphenate == true) append(""" style:hyphenate-words="true"""") else if (style.autoHyphenate == false) append(
            """ style:hyphenate-words="false""""
        )
        when (style.direction?.lowercase()) {
            "rtl" -> append(""" fo:direction="rtl"""")
            "ltr" -> append(""" fo:direction="ltr"""")
        }
        style.masterPageName?.let { append(""" style:master-page-name="${support.attr(it)}"""") }
        paragraphBorders(style)?.let { append(it) }
        style.shading?.fill?.let { append(""" fo:background-color="${support.attr(it)}"""") }
        style.dropCap?.let { dc ->
            append(""" style:drop-cap="true"""")
            dc.lengthPoints?.let { append(""" style:drop-cap-length="${support.decimal(it)}pt"""") }
        }
        style.tabs.take(3).forEachIndexed { index, tab ->
            val suffix = if (index == 0) "" else "_${index + 1}"
            append(""" style:tab-stop-position$suffix="${support.decimal(tab.positionPoints)}pt""")
            append(""" style:tab-stop-alignment$suffix="${tabAlignment(tab.alignment)}"""")
            tab.leader?.let { append(""" style:leader-style$suffix="${support.attr(it)}"""") }
        }
    }

    private fun paragraphBorders(style: ParagraphStyle): String? {
        if (style.borders.isEmpty()) return null
        val sides = listOf("top", "right", "bottom", "left")
        val values = mutableListOf<String>()
        style.borders.take(4).forEachIndexed { index, border ->
            val width = border.widthPoints ?: 0.5
            val color = border.color?.removePrefix("#") ?: "000000"
            values += """${border.style ?: "solid"} ${support.decimal(width)}pt #$color"""
        }
        if (values.size == 1) {
            return values.map { """ fo:border="${support.attr(it)}"""" }.joinToString("")
        }
        return values.take(4).mapIndexed { index, value ->
            """ fo:border-${sides[index]}="${support.attr(value)}""""
        }.joinToString("")
    }

    private fun paragraphTextProperties(style: ParagraphStyle): String {
        val run = style.defaultRunStyle ?: return ""
        return """<style:text-properties${
            buildString {
                run.fontSizePoints?.let { append(""" fo:font-size="${support.decimal(it)}pt"""") }
                run.color?.let { append(""" fo:color="#${support.attr(it.removePrefix("#"))}"""") }
                if (run.bold == true) append(""" fo:font-weight="bold"""")
                if (run.italic == true) append(""" fo:font-style="italic"""")
                run.fontAscii?.let { append(""" fo:font-family="${support.attr(it)}"""") }
            }
        }</style:text-properties>"""
    }

    private fun tabAlignment(alignment: String?): String = when (alignment?.lowercase()) {
        "center" -> "center"
        "right", "end" -> "end"
        "decimal" -> "decimal"
        else -> "start"
    }
}
