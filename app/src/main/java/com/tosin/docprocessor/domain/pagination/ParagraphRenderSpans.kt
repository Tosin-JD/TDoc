package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/** Materializes the authored list label into the run stream used by measurement. */
internal fun DocumentElement.Paragraph.renderSpans(): List<TextSpan> =
    listLabel?.let { label ->
        listOf(
            TextSpan(
                text = "$label ",
                fontFamily = listInfo?.bulletFont,
                fontSize = listInfo?.bulletSizePoints,
                color = listInfo?.markerColor,
                isBold = listInfo?.markerBold == true,
                isItalic = listInfo?.markerItalic == true
            )
        ) + spans
    } ?: spans

/**
 * Heading runs used by measurement and layout. Authored span formatting wins;
 * runs without a size fall back to the level's print size, and a heading with
 * no bold run at all keeps the conventional bold heading appearance.
 */
internal fun DocumentElement.SectionHeader.renderSpans(): List<TextSpan> {
    val base = contentSpans()
    val fallbackSize = PrintHeadingFont.size(level)
    val anyBold = base.any { it.isBold }
    return base.map { span ->
        span.copy(
            fontSize = span.fontSize ?: fallbackSize,
            isBold = span.isBold || !anyBold
        )
    }
}
