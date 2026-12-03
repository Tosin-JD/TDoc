package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement

object StyleDeletionPolicy {

    val PROTECTED_BUILT_IN_STYLES = setOf(
        "Normal", "DefaultParagraphFont", "TableGrid",
        "Heading1", "Heading2", "Heading3", "Heading4",
        "Heading5", "Heading6", "Heading7", "Heading8", "Heading9"
    )

    fun isDeletable(styleId: String): Boolean = !PROTECTED_BUILT_IN_STYLES.contains(styleId)

    /**
     * Aliased keys for [styleId]. RTF catalogues register each style under both
     * its numeric id and its name, so removing a single key would leave the
     * style visible through its alias.
     */
    fun paragraphAliases(catalogue: StyleCatalogue, styleId: String): Set<String> =
        catalogue.paragraphStyles.filterKeys { key ->
            key == styleId || catalogue.paragraphStyles[key]?.styleId == styleId
        }.keys

    fun characterAliases(catalogue: StyleCatalogue, styleId: String): Set<String> =
        catalogue.textStyles.filterKeys { key ->
            key == styleId || catalogue.textStyles[key]?.characterStyleId == styleId
        }.keys

    fun deleteParagraphStyle(
        catalogue: StyleCatalogue,
        elements: List<DocumentElement>,
        styleId: String
    ): Pair<StyleCatalogue, List<DocumentElement>> {
        if (!isDeletable(styleId)) return catalogue to elements

        val deletedStyle = catalogue.paragraphStyles[styleId] ?: return catalogue to elements
        val aliases = paragraphAliases(catalogue, styleId)
        val fallbackStyleId = deletedStyle.basedOn ?: "Normal"
        val fallbackStyle = catalogue.paragraphStyles[fallbackStyleId] ?: catalogue.defaultParagraphStyle

        // 1. Remove from catalogue and repoint child styles
        val newParagraphStyles = (catalogue.paragraphStyles - aliases).mapValues { (_, style) ->
            var updated = style
            if (updated.basedOn == styleId) updated = updated.copy(basedOn = fallbackStyleId)
            if (updated.next == styleId) updated = updated.copy(next = fallbackStyleId)
            updated
        }

        val updatedCatalogue = catalogue.copy(paragraphStyles = newParagraphStyles)

        // 2. Reassign document paragraphs
        val updatedElements = elements.map { element ->
            if (element is DocumentElement.Paragraph && element.style.styleId == styleId) {
                element.copy(
                    style = element.style.copy(
                        styleId = fallbackStyleId,
                        styleName = fallbackStyle.styleName ?: fallbackStyleId
                    )
                )
            } else {
                element
            }
        }

        return updatedCatalogue to updatedElements
    }

    fun deleteCharacterStyle(
        catalogue: StyleCatalogue,
        elements: List<DocumentElement>,
        styleId: String
    ): Pair<StyleCatalogue, List<DocumentElement>> {
        if (!isDeletable(styleId)) return catalogue to elements

        val deletedStyle = catalogue.textStyles[styleId] ?: return catalogue to elements
        val aliases = characterAliases(catalogue, styleId)
        val fallbackStyleId = deletedStyle.basedOn

        val newTextStyles = (catalogue.textStyles - aliases).mapValues { (_, style) ->
            if (style.basedOn == styleId) style.copy(basedOn = fallbackStyleId) else style
        }
        val updatedCatalogue = catalogue.copy(textStyles = newTextStyles)

        val updatedElements = elements.map { element ->
            if (element is DocumentElement.Paragraph) {
                val newSpans = element.spans.map { span ->
                    if (span.characterStyleId == styleId) {
                        span.copy(
                            characterStyleId = fallbackStyleId,
                            characterStyleName = fallbackStyleId?.let { catalogue.textStyles[it]?.characterStyleName ?: it }
                        )
                    } else {
                        span
                    }
                }
                element.copy(spans = newSpans)
            } else {
                element
            }
        }

        return updatedCatalogue to updatedElements
    }
}
