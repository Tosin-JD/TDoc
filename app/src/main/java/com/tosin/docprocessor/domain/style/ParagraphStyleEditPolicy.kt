package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.model.DocumentElement

object ParagraphStyleEditPolicy {

    fun generateStyleId(name: String, existingIds: Set<String>): String {
        val sanitized = name.trim()
            .split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.isNotBlank() }
            .mapIndexed { idx, part ->
                if (idx == 0) part.replaceFirstChar { it.lowercase() }
                else part.replaceFirstChar { it.uppercase() }
            }
            .joinToString("")
            .ifEmpty { "CustomStyle" }

        val baseId = sanitized.replaceFirstChar { it.uppercase() }
        var candidate = baseId
        var counter = 1
        while (candidate in existingIds) {
            candidate = "${baseId}$counter"
            counter++
        }
        return candidate
    }

    fun validateName(name: String, existingNames: Collection<String>): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Style name cannot be empty"
        if (existingNames.any { it.equals(trimmed, ignoreCase = true) }) {
            return "A style with this name already exists"
        }
        return null
    }

    fun createStyle(
        name: String,
        basedOn: String? = "Normal",
        paragraphProperties: ParagraphStyle = ParagraphStyle(),
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, ParagraphStyle> {
        val trimmed = name.trim().ifEmpty { "CustomStyle" }
        val styleId = generateStyleId(trimmed, catalogue.paragraphStyles.keys)

        val newStyle = paragraphProperties.copy(
            styleId = styleId,
            styleName = trimmed,
            basedOn = basedOn,
            next = paragraphProperties.next ?: basedOn ?: "Normal"
        )

        val updatedCatalogue = catalogue.copy(
            paragraphStyles = catalogue.paragraphStyles + (styleId to newStyle)
        )
        return updatedCatalogue to newStyle
    }

    fun fromSelection(
        paragraph: DocumentElement.Paragraph,
        name: String,
        basedOn: String? = "Normal",
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, ParagraphStyle> {
        val firstSpan = paragraph.spans.firstOrNull()
        val runStyle = TextStyle(
            fontAscii = firstSpan?.fontFamily,
            fontSizePoints = firstSpan?.fontSize?.toDouble(),
            bold = firstSpan?.isBold?.takeIf { it },
            italic = firstSpan?.isItalic?.takeIf { it },
            color = firstSpan?.color
        )

        val pProps = ParagraphStyle(
            alignment = when (paragraph.style.alignment) {
                ParagraphAlignment.CENTER -> TextAlignment.CENTER
                ParagraphAlignment.END -> TextAlignment.END
                ParagraphAlignment.JUSTIFIED -> TextAlignment.JUSTIFIED
                ParagraphAlignment.DISTRIBUTED -> TextAlignment.DISTRIBUTED
                else -> TextAlignment.START
            },
            spaceBeforePoints = paragraph.style.spacing.before?.div(20.0),
            spaceAfterPoints = paragraph.style.spacing.after?.div(20.0),
            indentationStartPoints = paragraph.style.indentation.left?.div(20.0),
            indentationEndPoints = paragraph.style.indentation.right?.div(20.0),
            firstLineIndentPoints = paragraph.style.indentation.firstLine?.div(20.0),
            hangingIndentPoints = paragraph.style.indentation.hanging?.div(20.0),
            defaultRunStyle = runStyle
        )

        return createStyle(name, basedOn, pProps, catalogue)
    }
}
