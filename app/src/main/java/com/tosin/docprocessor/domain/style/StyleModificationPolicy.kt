package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.model.DocumentElement

object StyleModificationPolicy {

    fun updateParagraphStyleFromSelection(
        catalogue: StyleCatalogue,
        elements: List<DocumentElement>,
        targetParagraph: DocumentElement.Paragraph
    ): Pair<StyleCatalogue, List<DocumentElement>> {
        val styleId = targetParagraph.style.styleId ?: return catalogue to elements
        val existingStyle = catalogue.paragraphStyles[styleId] ?: catalogue.defaultParagraphStyle

        val firstSpan = targetParagraph.spans.firstOrNull()
        val runStyle = if (firstSpan != null) {
            TextStyle(
                fontAscii = firstSpan.fontFamily,
                fontSizePoints = firstSpan.fontSize?.toDouble(),
                bold = firstSpan.isBold.takeIf { it },
                italic = firstSpan.isItalic.takeIf { it },
                color = firstSpan.color
            )
        } else existingStyle.defaultRunStyle

        val updatedStyle = existingStyle.copy(
            alignment = when (targetParagraph.style.alignment) {
                ParagraphAlignment.CENTER -> TextAlignment.CENTER
                ParagraphAlignment.END -> TextAlignment.END
                ParagraphAlignment.JUSTIFIED -> TextAlignment.JUSTIFIED
                ParagraphAlignment.DISTRIBUTED -> TextAlignment.DISTRIBUTED
                else -> TextAlignment.START
            },
            spaceBeforePoints = targetParagraph.style.spacing.before?.div(20.0),
            spaceAfterPoints = targetParagraph.style.spacing.after?.div(20.0),
            indentationStartPoints = targetParagraph.style.indentation.left?.div(20.0),
            indentationEndPoints = targetParagraph.style.indentation.right?.div(20.0),
            firstLineIndentPoints = targetParagraph.style.indentation.firstLine?.div(20.0),
            hangingIndentPoints = targetParagraph.style.indentation.hanging?.div(20.0),
            defaultRunStyle = runStyle
        )

        val updatedCatalogue = catalogue.copy(
            paragraphStyles = catalogue.paragraphStyles + (styleId to updatedStyle)
        )

        // Cascade update to all paragraphs sharing this styleId
        val updatedElements = elements.map { element ->
            if (element is DocumentElement.Paragraph && element.style.styleId == styleId) {
                element.copy(
                    style = element.style.copy(
                        alignment = targetParagraph.style.alignment,
                        spacing = targetParagraph.style.spacing,
                        indentation = targetParagraph.style.indentation
                    )
                )
            } else {
                element
            }
        }

        return updatedCatalogue to updatedElements
    }

    fun modifyParagraphStyle(
        catalogue: StyleCatalogue,
        styleId: String,
        updatedStyle: ParagraphStyle,
        elements: List<DocumentElement>
    ): Pair<StyleCatalogue, List<DocumentElement>> {
        val newCatalogue = catalogue.copy(
            paragraphStyles = catalogue.paragraphStyles + (styleId to updatedStyle)
        )

        val updatedElements = elements.map { element ->
            if (element is DocumentElement.Paragraph && element.style.styleId == styleId) {
                element.copy(
                    style = element.style.copy(
                        alignment = when (updatedStyle.alignment) {
                            TextAlignment.CENTER -> ParagraphAlignment.CENTER
                            TextAlignment.END -> ParagraphAlignment.END
                            TextAlignment.JUSTIFIED -> ParagraphAlignment.JUSTIFIED
                            TextAlignment.DISTRIBUTED -> ParagraphAlignment.DISTRIBUTED
                            else -> ParagraphAlignment.START
                        },
                        spacing = element.style.spacing.copy(
                            before = updatedStyle.spaceBeforePoints?.times(20)?.toInt() ?: element.style.spacing.before,
                            after = updatedStyle.spaceAfterPoints?.times(20)?.toInt() ?: element.style.spacing.after
                        ),
                        indentation = element.style.indentation.copy(
                            left = updatedStyle.indentationStartPoints?.times(20)?.toInt() ?: element.style.indentation.left,
                            right = updatedStyle.indentationEndPoints?.times(20)?.toInt() ?: element.style.indentation.right
                        )
                    )
                )
            } else {
                element
            }
        }

        return newCatalogue to updatedElements
    }
}
