package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.editor.CharacterFormatStatePolicy
import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Character-style gallery policy (WF-D30).
 *
 * Named character styles come from the parsed [com.tosin.docprocessor.domain.document.model.StyleCatalogue]
 * (`textStyles`). Applying a style resolves its [TextStyle] into direct
 * formatting plus a style identity stored on [TextSpan.characterStyleId] so
 * writers can emit `w:rStyle` where supported.
 */
object CharacterStylePolicy {

    data class CharacterStyleEntry(
        val id: String,
        val name: String,
        val style: TextStyle
    )

    /** Catalog entries from a parsed style catalogue (empty when none). */
    fun catalog(
        textStyles: Map<String, TextStyle>
    ): List<CharacterStyleEntry> = textStyles
        .map { (id, style) ->
            CharacterStyleEntry(
                id = style.characterStyleId ?: id,
                name = style.characterStyleName ?: id,
                style = style
            )
        }
        .sortedBy { it.name.lowercase() }
        .distinctBy { it.id }

    /** Converts a rich [TextStyle] into an applicable [CharacterFormat] patch. */
    fun toPatch(style: TextStyle): CharacterFormat = CharacterFormat(
        bold = style.bold,
        italic = style.italic,
        isStrikethrough = style.strike,
        isSuperscript = style.verticalAlign ==
                com.tosin.docprocessor.domain.document.model.style.VerticalAlign.SUPERSCRIPT,
        isSubscript = style.verticalAlign ==
                com.tosin.docprocessor.domain.document.model.style.VerticalAlign.SUBSCRIPT,
        underlineKind = style.underline,
        underlineColor = style.underlineColor?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        color = style.color?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        highlightColor = style.highlight?.let { CharacterValue.Set(it) }
            ?: CharacterValue.Keep,
        shading = style.shading?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        fontFamily = (style.fontAscii ?: style.fontHAnsi)
            ?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        fontSizePoints = style.fontSizePoints?.toFloat()
            ?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        letterSpacingPoints = style.letterSpacingPoints?.toFloat()
            ?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        kerningPoints = style.kerningPoints?.toFloat()
            ?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        positionPoints = style.positionPoints?.toFloat()
            ?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep,
        isSmallCaps = style.smallCaps,
        isAllCaps = style.caps,
        isHidden = style.hidden,
        language = style.language?.let { CharacterValue.Set(it) } ?: CharacterValue.Keep
    )
}
