package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle as LegacyParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.style.DocumentGrid
import com.tosin.docprocessor.domain.document.model.style.DocumentGridType
import com.tosin.docprocessor.domain.document.model.style.LineNumberRestart
import com.tosin.docprocessor.domain.document.model.style.LineNumbering
import com.tosin.docprocessor.domain.document.model.style.PageMargins
import com.tosin.docprocessor.domain.document.model.style.PageOrientation
import com.tosin.docprocessor.domain.document.model.style.PageStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle as ExportParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.document.model.style.TabStop
import com.tosin.docprocessor.domain.document.model.style.TextAlignment

/** Converts legacy section and paragraph style records into export styles. */
internal class LegacyStyleProjection {

    /** Rebuilds page setup from the editable flat section properties. */
    fun sectionStyle(properties: SectionProperties): SectionStyle {
        fun points(value: Int?) = value?.toDouble()?.div(20.0)
        val lineNumbering = if (properties.lineNumberingCountBy != null ||
            properties.lineNumberingStart != null || properties.lineNumberingDistance != null
        ) {
            LineNumbering(
                countBy = properties.lineNumberingCountBy?.takeIf { it > 0 } ?: 1,
                start = properties.lineNumberingStart ?: 1,
                distancePoints = points(properties.lineNumberingDistance),
                restart = LineNumberRestart.fromString(properties.lineNumberingRestart)
            )
        } else null
        val docGrid = if (properties.docGridType != null ||
            properties.docGridLinePitch != null || properties.docGridCharSpace != null
        ) {
            DocumentGrid(
                type = DocumentGridType.fromString(properties.docGridType),
                linePitchPoints = points(properties.docGridLinePitch),
                charSpacePoints = points(properties.docGridCharSpace)
            )
        } else null
        return SectionStyle(
            index = properties.sectionIndex,
            type = properties.type,
            page = PageStyle(
                widthPoints = points(properties.pageWidth),
                heightPoints = points(properties.pageHeight),
                orientation = properties.orientation?.uppercase()?.let {
                    runCatching { PageOrientation.valueOf(it) }.getOrNull()
                },
                margins = PageMargins(
                    topPoints = points(properties.margins.top),
                    rightPoints = points(properties.margins.right),
                    bottomPoints = points(properties.margins.bottom),
                    leftPoints = points(properties.margins.left),
                    headerPoints = points(properties.headerEdge),
                    footerPoints = points(properties.footerEdge),
                    gutterPoints = points(properties.gutter)
                ),
                columns = properties.columnCount,
                columnSpacingPoints = points(properties.columnSpacing),
                columnWidths = properties.columnWidths.map { points(it) },
                verticalAlign = properties.verticalAlign,
                pageBorders = properties.pageBorders,
                pageBorderOffset = properties.pageBorderOffset,
                lineNumbering = lineNumbering,
                docGrid = docGrid,
                background = properties.pageBackground,
                headerSpacingPoints = properties.headerSpacing?.div(20.0),
                footerSpacingPoints = properties.footerSpacing?.div(20.0),
                headerBorder = properties.headerBorder,
                footerBorder = properties.footerBorder,
                notePlacement = properties.notePlacement
            ),
            pageNumberStart = properties.pageNumberStart,
            pageNumberFormat = properties.pageNumberFormat,
            pageNumberPlacement = properties.pageNumberPlacement,
            hasDifferentFirstPage = properties.hasDifferentFirstPage,
            hasDifferentEvenOdd = properties.hasDifferentEvenOdd
        )
    }

    /** Converts twip-based legacy paragraph metrics into point-based export style. */
    fun paragraphStyle(style: LegacyParagraphStyle): ExportParagraphStyle = ExportParagraphStyle(
        styleId = style.styleId,
        styleName = style.styleName,
        alignment = when (style.alignment) {
            ParagraphAlignment.END -> TextAlignment.END
            ParagraphAlignment.CENTER -> TextAlignment.CENTER
            ParagraphAlignment.JUSTIFIED -> TextAlignment.JUSTIFIED
            ParagraphAlignment.DISTRIBUTED -> TextAlignment.DISTRIBUTED
            else -> TextAlignment.START
        },
        indentationStartPoints = style.indentation.left?.div(20.0),
        indentationEndPoints = style.indentation.right?.div(20.0),
        firstLineIndentPoints = style.indentation.firstLine?.div(20.0),
        hangingIndentPoints = style.indentation.hanging?.div(20.0),
        spaceBeforePoints = style.spacing.before?.div(20.0),
        spaceAfterPoints = style.spacing.after?.div(20.0),
        lineSpacing = style.spacing.line?.let { line ->
            when (style.spacing.lineRule) {
                LineSpacingRule.AUTO -> line / 240.0
                else -> line / 20.0
            }
        },
        lineSpacingRule = when (style.spacing.lineRule) {
            LineSpacingRule.AUTO -> "auto"
            LineSpacingRule.AT_LEAST -> "atLeast"
            LineSpacingRule.EXACT -> "exact"
            null -> null
        },
        keepNext = style.keepWithNext,
        keepLines = style.keepLinesTogether,
        pageBreakBefore = style.pageBreakBefore,
        widowControl = style.widowControl,
        outlineLevel = style.outlineLevel,
        tabs = style.tabs.map {
            TabStop(
                positionPoints = it.position / 20.0,
                alignment = it.alignment,
                leader = it.leader
            )
        },
        borders = style.borders,
        shading = style.shading,
        contextualSpacing = style.contextualSpacing,
        beforeAutospacing = style.beforeAutospacing,
        afterAutospacing = style.afterAutospacing,
        autoHyphenate = style.autoHyphenate,
        hyphenationZonePoints = style.hyphenationZone?.div(20.0),
        direction = style.direction?.name?.lowercase(),
        dropCap = style.dropCap
    )
}
