package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.model.layout.LineNumberMark
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.pagination.UnitConverter

/* Page furniture painted on the canvas: colours, line numbers and borders. */

/** Theme- and document-resolved colours for one printed page. */
data class PageChromeColors(
    val tokens: DocumentColorTokens,
    val pageColor: Color,
    val pageBorderColor: Color?,
    val highlightColor: Color
)

/** Resolves authored page colours once per composition and animates the page fill. */
@Composable
internal fun rememberPageChromeColors(
    pageBackground: String?,
    authoredBorderColor: String?,
    isDarkMode: Boolean,
    highlightColor: Color
): PageChromeColors {
    val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
    // Document-authored page fill (`w:background`/ODF) resolved for the
    // current theme; absent shading keeps the theme page colour.
    val resolvedPageColor = DocumentTextColorResolver.resolveBackgroundColor(
        pageBackground, tokens, isDarkMode, tokens.pageBackground
    )?.let { Color(it) }
        ?: Color(tokens.pageBackground)
    val pageColor by animateColorAsState(
        targetValue = resolvedPageColor,
        label = "print-page"
    )
    val pageBorderColor = DocumentTextColorResolver.resolveBorderColor(
        authoredBorderColor, tokens, isDarkMode, resolvedPageColor.toArgb()
    ).let { Color(it) }
        .takeIf { authoredBorderColor != null }
    return PageChromeColors(tokens, pageColor, pageBorderColor, highlightColor)
}

/** WF-J13: line numbers in the margin gutter. */
internal fun DrawScope.drawLineNumbers(
    marks: List<LineNumberMark>,
    dimensions: PageDimensions,
    unitConverter: UnitConverter,
    pxPerPt: Float,
    tokens: DocumentColorTokens
) {
    if (marks.isEmpty()) return
    val numberColor = Color(tokens.secondaryText)
    val numberPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = numberColor.toArgb()
        textSize = unitConverter.ptToPx(9f)
        textAlign = android.graphics.Paint.Align.RIGHT
    }
    val distancePx = unitConverter.ptToPx(
        dimensions.lineNumberingDistancePt.takeIf { it > 0f } ?: 144f
    )
    val numberX = unitConverter.ptToPx(dimensions.marginLeft - distancePx / pxPerPt)
    marks.forEach { mark ->
        drawContext.canvas.nativeCanvas.drawText(
            mark.number.toString(),
            numberX,
            unitConverter.ptToPx(mark.yPt) + numberPaint.textSize,
            numberPaint
        )
    }
}

/** WF-J12: document-authored borders around the page or text area. */
internal fun DrawScope.drawPageBorders(
    dimensions: PageDimensions,
    unitConverter: UnitConverter,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    pageColorArgb: Int
) {
    val borders = dimensions.pageBorders ?: return
    val offsetFromPage = dimensions.pageBorderOffset == "page"
    val left = unitConverter.ptToPx(
        if (offsetFromPage) 0f else dimensions.marginLeft
    )
    val top = unitConverter.ptToPx(
        if (offsetFromPage) 0f else dimensions.marginTop
    )
    val right = unitConverter.ptToPx(
        if (offsetFromPage) dimensions.width
        else dimensions.marginLeft + dimensions.printableWidth
    )
    val bottom = unitConverter.ptToPx(
        if (offsetFromPage) dimensions.height
        else dimensions.height - dimensions.marginBottom
    )
    val borderColor = Color(
        DocumentTextColorResolver.resolveBorderColor(
            borders.top?.color ?: borders.left?.color,
            tokens, isDarkMode, pageColorArgb
        )
    )
    val strokeWidth = 1.dp.toPx()
    borders.top?.let {
        drawLine(borderColor, Offset(left, top), Offset(right, top), strokeWidth)
    }
    borders.bottom?.let {
        drawLine(borderColor, Offset(left, bottom), Offset(right, bottom), strokeWidth)
    }
    borders.left?.let {
        drawLine(borderColor, Offset(left, top), Offset(left, bottom), strokeWidth)
    }
    borders.right?.let {
        drawLine(borderColor, Offset(right, top), Offset(right, bottom), strokeWidth)
    }
}
