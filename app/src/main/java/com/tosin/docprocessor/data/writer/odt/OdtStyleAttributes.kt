package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.TextAlignment

/** Pure builders for ODF border, padding and alignment attributes. */
internal object OdtStyleAttributes {

    /** Serialises per-side ODF borders as `fo:border[-side]` attributes. */
    fun borderAttributes(borders: CellBorders?, support: OdtXmlSupport): String {
        if (borders == null) return ""
        val sides = listOf(
            "top" to borders.top,
            "right" to borders.right,
            "bottom" to borders.bottom,
            "left" to borders.left
        )
        val values = sides.map { (_, border) -> border?.let { borderValue(it, support) } }
        if (values.all { it != null } && values.distinct().size == 1) {
            return """ fo:border="${support.attr(values.first()!!)}""""
        }
        return buildString {
            sides.forEach { (side, border) ->
                border?.let { append(""" fo:border-$side="${support.attr(borderValue(it, support))}"""") }
            }
        }
    }

    fun borderValue(border: Border, support: OdtXmlSupport): String {
        val style = when (border.style?.lowercase()) {
            "none", "nil", "non" -> "none"
            "double" -> "double"
            "dotted", "dotdash" -> "dotted"
            "dashed", "dash", "wave" -> "dashed"
            else -> "solid"
        }
        if (style == "none") return "none"
        val color = support.odfColor(border.color) ?: "#000000"
        return "${support.decimal(border.widthPoints ?: 0.5)}pt $style $color"
    }

    /** Serialises cell margins as `fo:padding[-side]` attributes. */
    fun paddingAttributes(margins: CellBorders?, support: OdtXmlSupport): String {
        if (margins == null) return ""
        val sides = listOf(
            "top" to margins.top,
            "right" to margins.right,
            "bottom" to margins.bottom,
            "left" to margins.left
        )

        fun length(border: Border?): String? = border?.widthPoints?.let { "${support.decimal(it)}pt" }
        val values = sides.map { (_, border) -> length(border) }
        if (values.all { it != null } && values.distinct().size == 1) {
            return """ fo:padding="${support.attr(values.first()!!)}""""
        }
        return buildString {
            sides.forEach { (side, border) ->
                length(border)?.let { append(""" fo:padding-$side="$it"""") }
            }
        }
    }

    fun textAlign(alignment: TextAlignment): String = when (alignment) {
        TextAlignment.START -> "start"
        TextAlignment.END -> "end"
        TextAlignment.CENTER -> "center"
        TextAlignment.JUSTIFIED, TextAlignment.DISTRIBUTED -> "justify"
    }
}
