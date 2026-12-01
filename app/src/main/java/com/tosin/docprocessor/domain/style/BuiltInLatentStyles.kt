package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle

data class LatentStyleSpec(
    val styleId: String,
    val styleName: String,
    val type: String, // "paragraph" or "character"
    val basedOn: String? = "Normal",
    val next: String? = "Normal",
    val defaultParagraph: ParagraphStyle = ParagraphStyle(),
    val defaultText: TextStyle = TextStyle(),
    val uiPriority: Int = 99,
    val qFormat: Boolean = false
)

object BuiltInLatentStyles {
    val REGISTRY: Map<String, LatentStyleSpec> = listOf(
        LatentStyleSpec(
            styleId = "Heading4",
            styleName = "heading 4",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(outlineLevel = 3, keepNext = true, spaceBeforePoints = 2.0, spaceAfterPoints = 2.0),
            defaultText = TextStyle(bold = true, italic = true, fontSizePoints = 12.0),
            uiPriority = 9,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "Heading5",
            styleName = "heading 5",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(outlineLevel = 4, keepNext = true, spaceBeforePoints = 2.0, spaceAfterPoints = 2.0),
            defaultText = TextStyle(bold = true, fontSizePoints = 11.0),
            uiPriority = 9,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "Heading6",
            styleName = "heading 6",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(outlineLevel = 5, keepNext = true, spaceBeforePoints = 2.0, spaceAfterPoints = 2.0),
            defaultText = TextStyle(italic = true, fontSizePoints = 11.0),
            uiPriority = 9,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "Heading7",
            styleName = "heading 7",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(outlineLevel = 6, keepNext = true),
            defaultText = TextStyle(italic = true, fontSizePoints = 10.0),
            uiPriority = 9,
            qFormat = false
        ),
        LatentStyleSpec(
            styleId = "Heading8",
            styleName = "heading 8",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(outlineLevel = 7, keepNext = true),
            defaultText = TextStyle(fontSizePoints = 10.0),
            uiPriority = 9,
            qFormat = false
        ),
        LatentStyleSpec(
            styleId = "Heading9",
            styleName = "heading 9",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(outlineLevel = 8, keepNext = true),
            defaultText = TextStyle(fontSizePoints = 9.0),
            uiPriority = 9,
            qFormat = false
        ),
        LatentStyleSpec(
            styleId = "Title",
            styleName = "Title",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(spaceBeforePoints = 0.0, spaceAfterPoints = 12.0),
            defaultText = TextStyle(fontSizePoints = 28.0, bold = false),
            uiPriority = 10,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "Subtitle",
            styleName = "Subtitle",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(spaceBeforePoints = 0.0, spaceAfterPoints = 8.0),
            defaultText = TextStyle(fontSizePoints = 14.0, italic = true, colorTheme = "accent1"),
            uiPriority = 11,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "Quote",
            styleName = "Quote",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(
                alignment = TextAlignment.CENTER,
                indentationStartPoints = 36.0,
                indentationEndPoints = 36.0,
                spaceBeforePoints = 6.0,
                spaceAfterPoints = 6.0
            ),
            defaultText = TextStyle(italic = true),
            uiPriority = 29,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "IntenseQuote",
            styleName = "Intense Quote",
            type = "paragraph",
            basedOn = "Normal",
            next = "Normal",
            defaultParagraph = ParagraphStyle(
                alignment = TextAlignment.CENTER,
                indentationStartPoints = 36.0,
                indentationEndPoints = 36.0,
                spaceBeforePoints = 18.0,
                spaceAfterPoints = 18.0
            ),
            defaultText = TextStyle(italic = true, bold = true, colorTheme = "accent1"),
            uiPriority = 30,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "SubtleEmphasis",
            styleName = "Subtle Emphasis",
            type = "character",
            basedOn = null,
            next = null,
            defaultText = TextStyle(italic = true, colorTheme = "accent1"),
            uiPriority = 19,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "IntenseEmphasis",
            styleName = "Intense Emphasis",
            type = "character",
            basedOn = null,
            next = null,
            defaultText = TextStyle(bold = true, italic = true, colorTheme = "accent1"),
            uiPriority = 21,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "BookTitle",
            styleName = "Book Title",
            type = "character",
            basedOn = null,
            next = null,
            defaultText = TextStyle(italic = true, smallCaps = true),
            uiPriority = 32,
            qFormat = true
        ),
        LatentStyleSpec(
            styleId = "ListBullet",
            styleName = "List Bullet",
            type = "paragraph",
            basedOn = "Normal",
            next = "ListBullet",
            defaultParagraph = ParagraphStyle(indentationStartPoints = 18.0, hangingIndentPoints = 18.0),
            defaultText = TextStyle(),
            uiPriority = 48,
            qFormat = false
        ),
        LatentStyleSpec(
            styleId = "ListNumber",
            styleName = "List Number",
            type = "paragraph",
            basedOn = "Normal",
            next = "ListNumber",
            defaultParagraph = ParagraphStyle(indentationStartPoints = 18.0, hangingIndentPoints = 18.0),
            defaultText = TextStyle(),
            uiPriority = 49,
            qFormat = false
        )
    ).associateBy { it.styleId }
}
