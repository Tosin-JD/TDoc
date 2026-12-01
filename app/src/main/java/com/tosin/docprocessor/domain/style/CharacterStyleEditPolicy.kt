package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind

object CharacterStyleEditPolicy {

    fun validateName(name: String, existingNames: Collection<String>): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Character style name cannot be empty"
        if (existingNames.any { it.equals(trimmed, ignoreCase = true) }) {
            return "A character style with this name already exists"
        }
        return null
    }

    fun createStyle(
        name: String,
        textProperties: TextStyle = TextStyle(),
        basedOn: String? = null,
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, TextStyle> {
        val trimmed = name.trim().ifEmpty { "AccentText" }
        val styleId = ParagraphStyleEditPolicy.generateStyleId(trimmed, catalogue.textStyles.keys)

        val newStyle = textProperties.copy(
            characterStyleId = styleId,
            characterStyleName = trimmed,
            basedOn = basedOn
        )

        val updatedCatalogue = catalogue.copy(
            textStyles = catalogue.textStyles + (styleId to newStyle)
        )
        return updatedCatalogue to newStyle
    }

    fun fromSelection(
        span: TextSpan,
        name: String,
        basedOn: String? = null,
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, TextStyle> {
        val textStyle = TextStyle(
            fontAscii = span.fontFamily,
            fontSizePoints = span.fontSize?.toDouble(),
            bold = span.isBold.takeIf { it },
            italic = span.isItalic.takeIf { it },
            underline = when {
                span.underlineKind != null -> span.underlineKind
                span.isUnderline -> UnderlineKind.SINGLE
                else -> null
            },
            underlineColor = span.underlineColor,
            strike = span.isStrikethrough.takeIf { it },
            color = span.color,
            colorTheme = span.colorTheme,
            highlight = span.highlightColor
        )

        return createStyle(name, textStyle, basedOn, catalogue)
    }
}
