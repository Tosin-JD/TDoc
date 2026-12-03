package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement

object StyleRenamePolicy {

    fun renameParagraphStyle(
        catalogue: StyleCatalogue,
        elements: List<DocumentElement>,
        oldStyleId: String,
        newName: String
    ): Pair<StyleCatalogue, List<DocumentElement>> {
        val trimmed = newName.trim()
        val existing = catalogue.paragraphStyles[oldStyleId] ?: return catalogue to elements
        val isBuiltIn = !StyleDeletionPolicy.isDeletable(oldStyleId)

        // For built-in styles, preserve canonical styleId; for custom styles, migrate styleId
        val newStyleId = if (isBuiltIn) oldStyleId else ParagraphStyleEditPolicy.generateStyleId(trimmed, catalogue.paragraphStyles.keys - oldStyleId)
        val updatedStyle = existing.copy(styleId = newStyleId, styleName = trimmed)

        // 1. Rebuild catalogue
        val newMap = catalogue.paragraphStyles.toMutableMap()
        StyleDeletionPolicy.paragraphAliases(catalogue, oldStyleId).forEach(newMap::remove)
        newMap[newStyleId] = updatedStyle

        // Repoint child styles' basedOn & next
        newMap.forEach { (id, style) ->
            var changed = false
            var b = style.basedOn
            var n = style.next
            if (b == oldStyleId) { b = newStyleId; changed = true }
            if (n == oldStyleId) { n = newStyleId; changed = true }
            if (changed) newMap[id] = style.copy(basedOn = b, next = n)
        }

        val updatedCatalogue = catalogue.copy(paragraphStyles = newMap)

        // 2. Rewrite document elements
        val updatedElements = elements.map { element ->
            if (element is DocumentElement.Paragraph && element.style.styleId == oldStyleId) {
                element.copy(
                    style = element.style.copy(
                        styleId = newStyleId,
                        styleName = trimmed
                    )
                )
            } else {
                element
            }
        }

        return updatedCatalogue to updatedElements
    }

    fun renameCharacterStyle(
        catalogue: StyleCatalogue,
        elements: List<DocumentElement>,
        oldStyleId: String,
        newName: String
    ): Pair<StyleCatalogue, List<DocumentElement>> {
        val trimmed = newName.trim()
        val existing = catalogue.textStyles[oldStyleId] ?: return catalogue to elements
        val newStyleId = ParagraphStyleEditPolicy.generateStyleId(trimmed, catalogue.textStyles.keys - oldStyleId)
        val updatedStyle = existing.copy(characterStyleId = newStyleId, characterStyleName = trimmed)

        val newMap = catalogue.textStyles.toMutableMap()
        StyleDeletionPolicy.characterAliases(catalogue, oldStyleId).forEach(newMap::remove)
        newMap[newStyleId] = updatedStyle

        newMap.forEach { (id, style) ->
            if (style.basedOn == oldStyleId) {
                newMap[id] = style.copy(basedOn = newStyleId)
            }
        }
        val updatedCatalogue = catalogue.copy(textStyles = newMap)

        val updatedElements = elements.map { element ->
            if (element is DocumentElement.Paragraph) {
                val newSpans = element.spans.map { span ->
                    if (span.characterStyleId == oldStyleId) {
                        span.copy(
                            characterStyleId = newStyleId,
                            characterStyleName = trimmed
                        )
                    } else span
                }
                element.copy(spans = newSpans)
            } else element
        }

        return updatedCatalogue to updatedElements
    }
}
