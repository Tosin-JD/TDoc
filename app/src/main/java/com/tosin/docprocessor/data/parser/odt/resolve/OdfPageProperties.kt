package com.tosin.docprocessor.data.parser.odt.resolve

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.PageMargins
import com.tosin.docprocessor.domain.document.model.style.PageOrientation
import com.tosin.docprocessor.domain.document.model.style.PageStyle
import org.w3c.dom.Element

/** Parses ODF page layouts into [PageStyle]. */
object OdfPageProperties {

    /** Reads `style:page-layout-properties` from [pageLayout]. */
    fun parse(pageLayout: Element): PageStyle {
        val props = pageLayout.firstNs(Ns.STYLE, "page-layout-properties") ?: return PageStyle()
        val width = Units.parseOdfLength(props.attrNs(Ns.FO, "page-width"))
        val height = Units.parseOdfLength(props.attrNs(Ns.FO, "page-height"))
        val orientation = when (props.attrNs(Ns.STYLE, "print-orientation")?.lowercase()) {
            "landscape" -> PageOrientation.LANDSCAPE
            "portrait" -> PageOrientation.PORTRAIT
            else -> null
        }
        return PageStyle(
            widthPoints = width,
            heightPoints = height,
            orientation = orientation,
            margins = PageMargins(
                topPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-top")),
                rightPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-right")),
                bottomPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-bottom")),
                leftPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "margin-left")),
                headerPoints = Units.parseOdfLength(props.attrNs(Ns.STYLE, "header-height")),
                footerPoints = Units.parseOdfLength(props.attrNs(Ns.STYLE, "footer-height"))
            ),
            columns = props.attrNs(Ns.STYLE, "columns")?.toIntOrNull(),
            columnSpacingPoints = Units.parseOdfLength(props.attrNs(Ns.STYLE, "column-gap")),
            verticalAlign = props.attrNs(Ns.STYLE, "vertical-align")?.lowercase(),
            pageBorders = parsePageBorders(props),
            background = props.attrNs(Ns.FO, "background-color")
        )
    }

    /** Parses `fo:border*` page-border shorthands into per-side borders. */
    private fun parsePageBorders(props: Element): CellBorders? {
        fun side(attr: String) = props.attrNs(Ns.FO, attr)?.let {
            Border(
                style = it.substringAfterLast(' ').substringBefore(' ').takeIf { s -> s.isNotEmpty() },
                widthPoints = Units.parseOdfLength(it.split(' ').firstOrNull()),
                color = it.split(' ').lastOrNull()?.takeIf { c -> c.startsWith("#") || c.startsWith("rgb") }
            )
        }

        val borders = CellBorders(
            top = side("border-top") ?: side("border"),
            right = side("border-right") ?: side("border"),
            bottom = side("border-bottom") ?: side("border"),
            left = side("border-left") ?: side("border")
        )
        return borders.takeIf { it.hasAny() }
    }
}
