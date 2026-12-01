package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Immutable presentation-facing text style for a [DocumentBlock] (TODO2 Phase 1).
 *
 * The parser-facing [ParagraphStyle] keeps OOXML-specific fields; this model is
 * the stable input consumed by measurement and canvas rendering. All values are
 * document units (twips for indentation/spacing, points for font size).
 */
data class TextStyleModel(
    val alignment: ParagraphAlignment = ParagraphAlignment.START,
    val indentation: ParagraphIndentation = ParagraphIndentation(),
    val spacing: ParagraphSpacing = ParagraphSpacing(),
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val color: String? = null
) {
    companion object {
        fun from(style: ParagraphStyle, spans: List<TextSpan> = emptyList()): TextStyleModel {
            val lead = spans.firstOrNull()
            return TextStyleModel(
                alignment = style.alignment,
                indentation = style.indentation,
                spacing = style.spacing,
                fontFamily = lead?.fontFamily ?: lead?.fontHAnsi,
                fontSizePt = lead?.fontSize,
                bold = lead?.isBold ?: false,
                italic = lead?.isItalic ?: false,
                color = lead?.color
            )
        }
    }
}
