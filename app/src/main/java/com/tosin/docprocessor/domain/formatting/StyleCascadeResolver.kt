package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import com.tosin.docprocessor.domain.model.DocumentElement

object StyleCascadeResolver {

    /**
     * Resolves the full inheritance chain of a paragraph style in [catalogue]
     * starting from document defaults up through `basedOn` links, finally overlaid
     * by [directStyle].
     */
    fun resolveEffectiveParagraphStyle(
        directStyle: com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle,
        catalogue: StyleCatalogue
    ): ParagraphStyle {
        var effective = catalogue.defaultParagraphStyle
        val styleId = directStyle.styleId

        if (styleId != null) {
            val chain = resolveParagraphStyleChain(styleId, catalogue)
            chain.forEach { style ->
                effective = effective.mergedWith(style)
            }
        }

        // Overlay direct overrides from the element's ParagraphStyle
        val directOverlay = ParagraphStyle(
            styleId = directStyle.styleId,
            styleName = directStyle.styleName,
            alignment = when (directStyle.alignment) {
                ParagraphAlignment.START -> TextAlignment.START
                ParagraphAlignment.CENTER -> TextAlignment.CENTER
                ParagraphAlignment.END -> TextAlignment.END
                ParagraphAlignment.JUSTIFIED -> TextAlignment.JUSTIFIED
                ParagraphAlignment.DISTRIBUTED -> TextAlignment.DISTRIBUTED
            },
            spaceBeforePoints = directStyle.spacing.before?.div(20.0),
            spaceAfterPoints = directStyle.spacing.after?.div(20.0),
            indentationStartPoints = directStyle.indentation.left?.div(20.0),
            indentationEndPoints = directStyle.indentation.right?.div(20.0),
            firstLineIndentPoints = directStyle.indentation.firstLine?.div(20.0),
            hangingIndentPoints = directStyle.indentation.hanging?.div(20.0),
            outlineLevel = directStyle.outlineLevel,
            keepNext = directStyle.keepWithNext.takeIf { it },
            keepLines = directStyle.keepLinesTogether.takeIf { it },
            pageBreakBefore = directStyle.pageBreakBefore.takeIf { it },
            widowControl = directStyle.widowControl
        )

        return effective.mergedWith(directOverlay)
    }

    /**
     * Resolves the full cascade for a run [span]:
     * Document Defaults -> Paragraph Default Run Style -> Character Style Chain -> Direct Span Overrides.
     */
    fun resolveEffectiveRunStyle(
        span: TextSpan,
        effectiveParagraphStyle: ParagraphStyle,
        catalogue: StyleCatalogue
    ): TextStyle {
        var effective = catalogue.defaultTextStyle

        effectiveParagraphStyle.defaultRunStyle?.let { paraRun ->
            effective = effective.mergedWith(paraRun)
        }

        val charStyleId = span.characterStyleId
        if (charStyleId != null) {
            val chain = resolveCharacterStyleChain(charStyleId, catalogue)
            chain.forEach { charStyle ->
                effective = effective.mergedWith(charStyle)
            }
        }

        // Direct span formatting
        val directText = TextStyle(
            fontAscii = span.fontFamily,
            fontHAnsi = span.fontHAnsi ?: span.fontFamily,
            fontSizePoints = span.fontSize?.toDouble(),
            bold = if (span.isBold) true else null,
            italic = if (span.isItalic) true else null,
            underline = when {
                span.underlineKind != null -> span.underlineKind
                span.isUnderline -> UnderlineKind.SINGLE
                else -> null
            },
            underlineColor = span.underlineColor,
            strike = if (span.isStrikethrough) true else null,
            verticalAlign = when {
                span.isSuperscript -> VerticalAlign.SUPERSCRIPT
                span.isSubscript -> VerticalAlign.SUBSCRIPT
                else -> null
            },
            color = span.color,
            colorTheme = span.colorTheme,
            colorThemeTint = span.colorThemeTint,
            colorThemeShade = span.colorThemeShade,
            highlight = span.highlightColor,
            shading = span.shading,
            letterSpacingPoints = span.characterSpacing?.toDouble()
        )

        return effective.mergedWith(directText)
    }

    /**
     * Applies resolved style cascaded values back onto a [TextSpan] so renderers
     * that read [TextSpan] properties directly receive the inherited fonts, sizes, colors.
     */
    fun applyCascadeToSpan(
        span: TextSpan,
        effectiveParagraphStyle: ParagraphStyle,
        catalogue: StyleCatalogue
    ): TextSpan {
        val resolved = resolveEffectiveRunStyle(span, effectiveParagraphStyle, catalogue)
        return span.copy(
            fontFamily = resolved.fontAscii ?: span.fontFamily,
            fontSize = (resolved.fontSizePoints?.toFloat()) ?: span.fontSize,
            isBold = resolved.bold ?: span.isBold,
            isItalic = resolved.italic ?: span.isItalic,
            isUnderline = (resolved.underline != null && resolved.underline != UnderlineKind.NONE) || span.isUnderline,
            underlineKind = resolved.underline ?: span.underlineKind,
            underlineColor = resolved.underlineColor ?: span.underlineColor,
            isStrikethrough = (resolved.strike == true) || span.isStrikethrough,
            color = resolved.color ?: span.color,
            colorTheme = resolved.colorTheme ?: span.colorTheme,
            highlightColor = resolved.highlight ?: span.highlightColor,
            isSuperscript = (resolved.verticalAlign == VerticalAlign.SUPERSCRIPT) || span.isSuperscript,
            isSubscript = (resolved.verticalAlign == VerticalAlign.SUBSCRIPT) || span.isSubscript
        )
    }

    private fun resolveParagraphStyleChain(styleId: String, catalogue: StyleCatalogue): List<ParagraphStyle> {
        val chain = mutableListOf<ParagraphStyle>()
        val visited = mutableSetOf<String>()
        var currentId: String? = styleId

        while (currentId != null && visited.add(currentId)) {
            val style = catalogue.paragraphStyles[currentId] ?: break
            chain.add(style)
            currentId = style.basedOn
        }

        return chain.reversed()
    }

    private fun resolveCharacterStyleChain(styleId: String, catalogue: StyleCatalogue): List<TextStyle> {
        val chain = mutableListOf<TextStyle>()
        val visited = mutableSetOf<String>()
        var currentId: String? = styleId

        while (currentId != null && visited.add(currentId)) {
            val style = catalogue.textStyles[currentId] ?: break
            chain.add(style)
            currentId = style.basedOn
        }

        return chain.reversed()
    }
}
