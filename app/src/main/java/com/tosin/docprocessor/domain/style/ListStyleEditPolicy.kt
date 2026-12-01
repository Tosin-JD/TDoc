package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel
import com.tosin.docprocessor.domain.document.model.style.ListStyle

object ListStyleEditPolicy {

    fun createMultilevelNumberedStyle(
        name: String,
        isLegal: Boolean = false,
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, ListStyle> {
        val trimmed = name.trim().ifEmpty { "CustomNumberedList" }
        val styleId = ParagraphStyleEditPolicy.generateStyleId(trimmed, catalogue.listStyles.keys)

        val levels = (0..8).associateWith { lvl ->
            val levelText = if (lvl == 0) "%1." else (1..lvl + 1).joinToString(".", postfix = ".") { "%$it" }
            ListLevel(
                level = lvl,
                format = "decimal",
                levelText = levelText,
                start = 1,
                indentPoints = (lvl + 1) * 36.0,
                isLegal = isLegal
            )
        }

        val listStyle = ListStyle(
            styleId = styleId,
            styleName = trimmed,
            levels = levels,
            kind = ListKind.ORDERED
        )
        val updatedCatalogue = catalogue.copy(
            listStyles = catalogue.listStyles + (styleId to listStyle)
        )
        return updatedCatalogue to listStyle
    }

    fun createBulletListStyle(
        name: String,
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, ListStyle> {
        val trimmed = name.trim().ifEmpty { "CustomBulletList" }
        val styleId = ParagraphStyleEditPolicy.generateStyleId(trimmed, catalogue.listStyles.keys)

        val bullets = listOf("•", "◦", "▪", "▫", "➢", "★", "–", "✦", "•")
        val levels = (0..8).associateWith { lvl ->
            ListLevel(
                level = lvl,
                format = "bullet",
                levelText = bullets[lvl % bullets.size],
                start = 1,
                indentPoints = (lvl + 1) * 36.0,
                bulletChar = bullets[lvl % bullets.size]
            )
        }

        val listStyle = ListStyle(
            styleId = styleId,
            styleName = trimmed,
            levels = levels,
            kind = ListKind.UNORDERED
        )
        val updatedCatalogue = catalogue.copy(
            listStyles = catalogue.listStyles + (styleId to listStyle)
        )
        return updatedCatalogue to listStyle
    }

    fun standardPresets(catalogue: StyleCatalogue): List<ListStyle> {
        val standard = createMultilevelNumberedStyle("Numbered (1, 1.1, 1.1.1)", isLegal = false, catalogue).second
        val legal = createMultilevelNumberedStyle("Legal Numbering (1, 1.1)", isLegal = true, catalogue).second
        val bullet = createBulletListStyle("Bullet Hierarchy (•, ◦, ▪)", catalogue).second
        return listOf(standard, legal, bullet)
    }
}
