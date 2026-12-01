package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.DrawingInfo
import com.tosin.docprocessor.data.parser.internal.models.EmbeddedObjectInfo
import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.OpaqueNode
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import com.tosin.docprocessor.domain.formatting.BidiPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/** Inline drawing/opaque → flat element and rich text → [TextSpan] mapping. */
internal class LegacyDrawingProjector {

    fun unsupported(node: OpaqueNode): DocumentElement = DocumentElement.EmbeddedObject(
        info = EmbeddedObjectInfo(
            kind = node.localName ?: "unsupported",
            description = node.reason ?: "Unsupported content preserved; not rendered."
        )
    )

    fun drawingElement(drawing: InlineNode.Drawing): DocumentElement =
        if (!drawing.resourceId.isNullOrBlank()) {
            DocumentElement.Image(
                sourceUri = drawing.resourceId,
                altText = drawing.altText,
                caption = drawing.title,
                frameStyle = drawing.frameStyle,
                wrapKind = drawing.frameStyle.wrapKind
            )
        } else {
            val widthPt = drawing.frameStyle.widthPoints
            val heightPt = drawing.frameStyle.heightPoints
            DocumentElement.Drawing(
                info = DrawingInfo(
                    kind = "drawing",
                    isInline = drawing.frameStyle.anchor == FrameAnchor.INLINE,
                    widthEmu = widthPt?.let { (it * 914400f / 72f).toLong() },
                    heightEmu = heightPt?.let { (it * 914400f / 72f).toLong() },
                    altText = drawing.altText,
                    title = drawing.title,
                    wrapStyle = drawing.frameStyle.wrapStyle,
                    rotation = drawing.frameStyle.rotationDegrees?.toInt(),
                    fillColor = drawing.frameStyle.fillColor,
                    strokeColor = drawing.frameStyle.strokeColor,
                    frameStyle = drawing.frameStyle
                )
            )
        }

    /** Verbatim projection of the old `InlineNode.Text.toSpan` member extension. */
    fun toSpan(node: InlineNode.Text, style: TextStyle, hyperlink: HyperlinkInfo?): TextSpan {
        // R-04: `w:bCs`/`w:iCs`/`w:szCs` apply to complex-script runs.
        val complex = com.tosin.docprocessor.domain.formatting.ComplexScriptPolicy
            .containsComplexScript(node.text)
        val bold = if (complex) style.boldComplexScript ?: style.bold else style.bold
        val italic = if (complex) style.italicComplexScript ?: style.italic else style.italic
        val sizePt = if (complex) {
            style.fontSizeComplexScriptPoints ?: style.fontSizePoints
        } else {
            style.fontSizePoints
        }
        return TextSpan(
            text = node.text,
            isBold = bold == true,
            isItalic = italic == true,
            isUnderline = style.underline != null && style.underline != UnderlineKind.NONE,
            underlineKind = style.underline?.takeIf { it != UnderlineKind.NONE },
            underlineColor = style.underlineColor,
            isStrikethrough = style.strike == true,
            strikeKind = style.strikeKind,
            strikeColor = style.strikeColor,
            isSuperscript = style.verticalAlign == VerticalAlign.SUPERSCRIPT,
            isSubscript = style.verticalAlign == VerticalAlign.SUBSCRIPT,
            isHidden = style.hidden == true,
            fontFamily = style.fontAscii ?: style.fontHAnsi,
            fontHAnsi = style.fontHAnsi ?: style.fontAscii,
            fontEastAsia = style.fontEastAsia,
            fontComplexScript = style.fontComplexScript,
            fontSize = sizePt?.toFloat(),
            color = style.color?.removePrefix("#"),
            colorTheme = style.colorTheme,
            colorThemeTint = style.colorThemeTint,
            colorThemeShade = style.colorThemeShade,
            highlightColor = style.highlight,
            shading = style.shading,
            characterSpacing = style.letterSpacingPoints?.times(20)?.toInt(),
            kerningPoints = style.kerningPoints?.toFloat(),
            positionPoints = style.positionPoints?.toFloat(),
            language = style.language,
            isRtl = style.rightToLeft == true ||
                    BidiPolicy.parse(style.direction) == BidiPolicy.TextDirection.RTL,
            isSmallCaps = style.smallCaps == true,
            isAllCaps = style.caps == true,
            hasShadow = style.shadow == true,
            hasOutline = style.outline == true,
            isEmbossed = style.emboss == true,
            isEngraved = style.imprint == true,
            characterStyleId = style.characterStyleId,
            characterStyleName = style.characterStyleName,
            hyperlink = hyperlink
        )
    }
}
