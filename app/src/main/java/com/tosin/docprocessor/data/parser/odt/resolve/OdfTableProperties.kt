package com.tosin.docprocessor.data.parser.odt.resolve

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import org.w3c.dom.Element

/** Parses ODF table, cell and column properties. */
object OdfTableProperties {

    /** Reads `style:table-properties` into [TableStyle]. */
    fun parseTable(styleElement: Element): TableStyle {
        val props = styleElement.firstNs(Ns.STYLE, "table-properties") ?: return TableStyle()
        return TableStyle(
            styleName = styleElement.attrNs(Ns.STYLE, "name"),
            widthPoints = Units.parseOdfLength(props.attrNs(Ns.STYLE, "width") ?: props.attrNs(Ns.FO, "width")),
            alignment = when (props.attrNs(Ns.TABLE, "align")) {
                "center" -> TextAlignment.CENTER
                "right", "end" -> TextAlignment.END
                "left", "start", "margins" -> TextAlignment.START
                else -> null
            },
            shading = props.attrNs(Ns.FO, "background-color")?.let { Shading(fill = it) },
            borders = parseBorders(props),
            cellMargins = parsePadding(props)
        )
    }

    /** Reads `style:table-cell-properties` into [CellStyle]. */
    fun parseCell(styleElement: Element): CellStyle {
        val props = styleElement.firstNs(Ns.STYLE, "table-cell-properties")
        return CellStyle(
            widthPoints = Units.parseOdfLength(props?.attrNs(Ns.STYLE, "width")),
            verticalAlign = when (props?.attrNs(Ns.STYLE, "vertical-align")?.lowercase()) {
                "top" -> VerticalCellAlign.TOP
                "middle", "center" -> VerticalCellAlign.CENTER
                "bottom" -> VerticalCellAlign.BOTTOM
                else -> null
            },
            shading = props?.attrNs(Ns.FO, "background-color")?.let { Shading(fill = it) },
            borders = parseBorders(props),
            margins = parsePadding(props),
            textDirection = props?.attrNs(Ns.FO, "text-direction")
                ?: props?.attrNs(Ns.STYLE, "writing-mode")
        )
    }

    /**
     * Side-specific ODF borders: `fo:border-{top,right,bottom,left}` win per
     * side, falling back to the uniform `fo:border` for unspecified sides.
     */
    private fun parseBorders(props: Element?): CellBorders {
        if (props == null) return CellBorders()
        val uniform = props.attrNs(Ns.FO, "border")?.let { OdfBorderParser.parseBorder(it) }
        fun side(name: String): Border? =
            props.attrNs(Ns.FO, name)?.let { OdfBorderParser.parseBorder(it) } ?: uniform
        return CellBorders(
            top = side("border-top"),
            right = side("border-right"),
            bottom = side("border-bottom"),
            left = side("border-left")
        )
    }

    /** Cell padding from `fo:padding*` — never shares values with borders. */
    private fun parsePadding(props: Element?): CellBorders? {
        if (props == null) return null
        fun side(override: String?, fallback: String?): Border? =
            Units.parseOdfLength(override ?: fallback)?.let { Border(style = "padding", widthPoints = it) }

        val uniform = props.attrNs(Ns.FO, "padding")
        val margins = CellBorders(
            top = side(props.attrNs(Ns.FO, "padding-top"), uniform),
            right = side(props.attrNs(Ns.FO, "padding-right"), uniform),
            bottom = side(props.attrNs(Ns.FO, "padding-bottom"), uniform),
            left = side(props.attrNs(Ns.FO, "padding-left"), uniform)
        )
        return margins.takeIf {
            it.top != null || it.right != null || it.bottom != null || it.left != null
        }
    }

    /** Reads `style:table-column-properties` column width, when present. */
    fun parseColumnWidth(styleElement: Element?): Double? {
        val props = styleElement?.firstNs(Ns.STYLE, "table-column-properties") ?: return null
        return Units.parseOdfLength(props.attrNs(Ns.STYLE, "column-width"))
    }
}
