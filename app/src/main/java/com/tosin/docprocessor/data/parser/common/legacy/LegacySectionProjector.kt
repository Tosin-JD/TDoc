package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

/** Section geometry/type mapping from rich section styles to flat properties. */
internal class LegacySectionProjector {

    fun sectionProperties(node: BlockNode.SectionBreak): SectionProperties =
        sectionProperties(node.style, node.style.type, node.anchor?.part ?: "document")

    fun sectionProperties(
        style: SectionStyle,
        typeOverride: String? = null,
        source: String = "document"
    ): SectionProperties = SectionProperties(
        sectionIndex = style.index,
        source = source,
        type = typeOverride ?: style.type,
        pageWidth = style.page.widthPoints?.times(20)?.toInt(),
        pageHeight = style.page.heightPoints?.times(20)?.toInt(),
        orientation = style.page.orientation?.name?.lowercase(),
        headerEdge = style.page.margins.headerPoints?.times(20)?.toInt(),
        footerEdge = style.page.margins.footerPoints?.times(20)?.toInt(),
        gutter = style.page.margins.gutterPoints?.times(20)?.toInt(),
        margins = EdgeInsets(
            top = style.page.margins.topPoints?.times(20)?.toInt(),
            right = style.page.margins.rightPoints?.times(20)?.toInt(),
            bottom = style.page.margins.bottomPoints?.times(20)?.toInt(),
            left = style.page.margins.leftPoints?.times(20)?.toInt()
        ),
        columnCount = style.page.columns,
        columnSpacing = style.page.columnSpacingPoints?.times(20)?.toInt(),
        columnWidths = style.page.columnWidths.map { it?.times(20)?.toInt() },
        pageNumberStart = style.pageNumberStart,
        // WF-H7: authored page-number/chrome metadata flows into print chrome.
        pageNumberFormat = style.pageNumberFormat,
        pageNumberPlacement = style.pageNumberPlacement,
        headerSpacing = style.page.headerSpacingPoints?.times(20)?.toInt(),
        footerSpacing = style.page.footerSpacingPoints?.times(20)?.toInt(),
        headerBorder = style.page.headerBorder,
        footerBorder = style.page.footerBorder,
        notePlacement = style.page.notePlacement,
        verticalAlign = style.page.verticalAlign,
        pageBackground = style.page.background,
        pageBorders = style.page.pageBorders,
        pageBorderOffset = style.page.pageBorderOffset,
        lineNumberingCountBy = style.page.lineNumbering?.countBy
            ?: style.page.lineNumberingStep,
        lineNumberingStart = style.page.lineNumbering?.start,
        lineNumberingDistance = style.page.lineNumbering?.distancePoints?.times(20)?.toInt(),
        lineNumberingRestart = style.page.lineNumbering?.restart?.name?.lowercase(),
        hasDifferentFirstPage = style.hasDifferentFirstPage,
        hasDifferentEvenOdd = style.hasDifferentEvenOdd,
        docGridType = style.page.docGrid?.type?.name?.lowercase(),
        docGridLinePitch = style.page.docGrid?.linePitchPoints?.times(20)?.toInt(),
        docGridCharSpace = style.page.docGrid?.charSpacePoints?.times(20)?.toInt()
    )
}
