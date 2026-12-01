package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement

data class QuickStyleItem(
    val styleId: String,
    val styleName: String,
    val isCharacter: Boolean = false,
    val uiPriority: Int = 99,
    val isQuickStyle: Boolean = true,
    val fontAscii: String? = null,
    val fontSizePoints: Double? = null,
    val color: String? = null,
    val isBold: Boolean = false,
    val isItalic: Boolean = false
)

object StyleGalleryPolicy {

    private val PRIMARY_STYLE_IDS = setOf(
        "Normal", "Heading1", "Heading2", "Heading3",
        "Title", "Subtitle", "Quote", "IntenseQuote"
    )

    fun extractQuickStyles(catalogue: StyleCatalogue): List<QuickStyleItem> {
        val items = mutableListOf<QuickStyleItem>()

        // 1. Paragraph styles
        catalogue.paragraphStyles.forEach { (id, style) ->
            val isPrimary = PRIMARY_STYLE_IDS.contains(id) || style.qFormat == true
            if (isPrimary) {
                val runStyle = style.defaultRunStyle ?: TextStyle()
                items.add(
                    QuickStyleItem(
                        styleId = id,
                        styleName = style.styleName ?: id,
                        isCharacter = false,
                        uiPriority = style.uiPriority ?: if (id == "Normal") 0 else 10,
                        isQuickStyle = true,
                        fontAscii = runStyle.fontAscii,
                        fontSizePoints = runStyle.fontSizePoints,
                        color = runStyle.color,
                        isBold = runStyle.bold == true,
                        isItalic = runStyle.italic == true
                    )
                )
            }
        }

        // Always ensure Normal is present
        if (items.none { it.styleId == "Normal" }) {
            items.add(
                0,
                QuickStyleItem(
                    styleId = "Normal",
                    styleName = "Normal",
                    isCharacter = false,
                    uiPriority = 0,
                    isQuickStyle = true
                )
            )
        }

        // 2. Character styles marked as quick format
        catalogue.textStyles.forEach { (id, style) ->
            if (style.qFormat == true) {
                items.add(
                    QuickStyleItem(
                        styleId = id,
                        styleName = style.characterStyleName ?: id,
                        isCharacter = true,
                        uiPriority = style.uiPriority ?: 50,
                        isQuickStyle = true,
                        fontAscii = style.fontAscii,
                        fontSizePoints = style.fontSizePoints,
                        color = style.color,
                        isBold = style.bold == true,
                        isItalic = style.italic == true
                    )
                )
            }
        }

        return items.sortedBy { it.uiPriority }
    }

    fun findActiveStyleId(elements: List<DocumentElement>, selection: DocumentSelection?): String? {
        if (elements.isEmpty()) return "Normal"
        val blockId = selection?.elementId
            ?: (elements.firstOrNull { it is DocumentElement.Paragraph } as? DocumentElement.Paragraph)?.id
            ?: return "Normal"

        val target = elements.firstOrNull { it.id == blockId }
        return when (target) {
            is DocumentElement.Paragraph -> target.style.styleId ?: "Normal"
            is DocumentElement.SectionHeader -> "Heading${target.level}"
            else -> "Normal"
        }
    }
}
