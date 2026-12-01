package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * "Merge formatting" paste transform (WF-C18): pasted spans adopt the
 * destination's character properties while keeping structural emphasis.
 *
 * KEEP (from source): bold, italic, underline, strikethrough, super/subscript,
 * hyperlink, and the text itself.
 * DROP (adopt destination): fontFamily, fontSize, color, highlightColor,
 * shading, characterSpacing, language, hidden, and text effects
 * (shadow/outline/emboss/engrave/smallCaps/allCaps).
 */
object MergeFormatPolicy {

    fun merge(spans: List<TextSpan>, destination: TextSpan?): List<TextSpan> {
        val base = destination ?: TextSpan("")
        return spans.map { span ->
            span.copy(
                isBold = span.isBold,
                isItalic = span.isItalic,
                isUnderline = span.effectiveUnderlineKind() != com.tosin.docprocessor.domain.document.model.style.UnderlineKind.NONE,
                underlineKind = span.underlineKind,
                underlineColor = span.underlineColor,
                isStrikethrough = span.isStrikethrough,
                strikeKind = span.strikeKind,
                strikeColor = span.strikeColor,
                isSuperscript = span.isSuperscript,
                isSubscript = span.isSubscript,
                hyperlink = span.hyperlink,
                fontFamily = base.fontFamily,
                fontHAnsi = base.fontHAnsi,
                fontEastAsia = base.fontEastAsia,
                fontComplexScript = base.fontComplexScript,
                fontSize = base.fontSize,
                color = base.color,
                colorTheme = base.colorTheme,
                colorThemeTint = base.colorThemeTint,
                colorThemeShade = base.colorThemeShade,
                highlightColor = base.highlightColor,
                shading = base.shading,
                characterSpacing = base.characterSpacing,
                language = base.language,
                isHidden = base.isHidden,
                hasShadow = base.hasShadow,
                hasOutline = base.hasOutline,
                isEmbossed = base.isEmbossed,
                isEngraved = base.isEngraved,
                isSmallCaps = base.isSmallCaps,
                isAllCaps = base.isAllCaps
            )
        }
    }

    fun mergeBlocks(
        blocks: List<PastePolicy.PasteBlock>,
        destination: TextSpan?
    ): List<PastePolicy.PasteBlock> = blocks.map { block ->
        if (block.isHeading) block
        else block.copy(spans = merge(block.contentSpans, destination))
    }
}
